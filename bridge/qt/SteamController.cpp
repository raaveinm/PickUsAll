#include "SteamController.h"
#include "ProfileController.h"
#include <QDateTime>
#include <QDesktopServices>
#include <QFutureWatcher>
#include <QJsonArray>
#include <QJsonDocument>
#include <QRandomGenerator>
#include <QSettings>
#include <QUrl>
#include <QtConcurrentRun>
#ifdef Q_OS_MACOS
#include <Security/Security.h>
#endif

namespace {
struct Reply {
    int code;
    QJsonDocument data;
};

void receive(void *destination, const char *json) {
    *static_cast<QJsonDocument *>(destination) = QJsonDocument::fromJson(json);
}

// Each server has a separate login. Unsupported platforms keep tokens in memory only.
#ifdef Q_OS_MACOS
QByteArray keychain(const QString &server, const QByteArray *write = nullptr) {
    auto account = server.toCFString();
    auto query = CFDictionaryCreateMutable(nullptr, 0, &kCFTypeDictionaryKeyCallBacks,
                                           &kCFTypeDictionaryValueCallBacks);
    CFDictionarySetValue(query, kSecClass, kSecClassGenericPassword);
    CFDictionarySetValue(query, kSecAttrService, CFSTR("com.raaveinm.picasso.qt.session"));
    CFDictionarySetValue(query, kSecAttrAccount, account);
    CFRelease(account);
    QByteArray bytes;
    if (write) {
        auto result = SecItemDelete(query);
        if (result == errSecItemNotFound) result = errSecSuccess;
        if (!write->isEmpty() && result == errSecSuccess) {
            auto data = write->toCFData();
            CFDictionarySetValue(query, kSecValueData, data);
            result = SecItemAdd(query, nullptr);
            CFRelease(data);
        }
        if (result == errSecSuccess) bytes = "ok";
    } else {
        CFDictionarySetValue(query, kSecReturnData, kCFBooleanTrue);
        CFTypeRef data = nullptr;
        if (SecItemCopyMatching(query, &data) == errSecSuccess) {
            bytes = QByteArray::fromCFData(static_cast<CFDataRef>(data));
            CFRelease(data);
        }
    }
    CFRelease(query);
    return bytes;
}
#else
QByteArray keychain(const QString &server, const QByteArray *write = nullptr) {
    static QHash<QString,QByteArray> memory;
    if (!write) return memory.value(server);
    memory.insert(server, *write);
    return "ok";
}
#endif

QString normalized(QString input) {
    input = input.trimmed();
    if (input.isEmpty()) return {};
    if (!input.contains("://")) input.prepend("https://");
    QUrl url(input, QUrl::StrictMode);
    const bool local = QStringList{"localhost","127.0.0.1","::1"}.contains(url.host());
    if (!url.isValid() || url.host().isEmpty() || !url.userInfo().isEmpty() ||
        url.hasQuery() || url.hasFragment() || (!url.path().isEmpty() && url.path() != "/") ||
        (url.scheme() != "https" && !(local && url.scheme() == "http"))) return {};
    url.setPath({});
    return url.toString(QUrl::FullyEncoded);
}
}

SteamController::SteamController(QObject *parent) : QObject(parent) {
    deadline.setSingleShot(true);
    connect(&deadline, &QTimer::timeout, this, [this] {
        cancel();
        notice = tr("Время входа истекло. Повторите попытку.");
        emit stateChanged();
    });
    connect(&expiry, &QTimer::timeout, this, [this] {
        auto end = session["expires"].toString().toLongLong();
        if (end && end <= QDateTime::currentMSecsSinceEpoch()) logout();
    });
    expiry.start(30000);
    endpoint = normalized(QSettings().value("picasso/server", qEnvironmentVariable("PICASSO_SERVER", "https://pickusall.raaveinm.space")).toString());
    restore();
}

void SteamController::restore() {
    session = {};
    if (endpoint.isEmpty()) return;
    const auto saved = QJsonDocument::fromJson(keychain(endpoint)).object();
    const auto end = saved["expires"].toString().toLongLong();
    if (!saved["token"].toString().isEmpty() && !saved["id"].toString().isEmpty() &&
        (!end || end > QDateTime::currentMSecsSinceEpoch())) session = saved;
}

void SteamController::identity() {
    ++profileSerial;
    ++friendsSerial;
    ++storeSerial;
    emit stateChanged();
    emit identityChanged();
}

bool SteamController::selectServer(QString address) {
    const auto url = normalized(address);
    if (url.isEmpty()) {
        notice = tr("Введите HTTPS-адрес сервера или http://localhost с портом.");
        emit stateChanged();
        return false;
    }
    cancel();
    if (endpoint != url) {
        endpoint = url;
        QSettings().setValue("picasso/server", endpoint);
        restore();
        identity();
    }
    return true;
}

void SteamController::request(QJsonObject input, Handler handler) {
    auto *watcher = new QFutureWatcher<Reply>(this);
    connect(watcher, &QFutureWatcher<Reply>::finished, this, [watcher, handler] {
        auto reply = watcher->result();
        watcher->deleteLater();
        handler(reply.code, reply.data);
    });
    watcher->setFuture(QtConcurrent::run([bytes = QJsonDocument(input).toJson(QJsonDocument::Compact)]() mutable {
        auto key = qEnvironmentVariable("STEAM_API_KEY").trimmed().toUtf8();
        if (key.isEmpty()) key = QSettings(PICASSO_PROPERTIES, QSettings::IniFormat)
            .value("STEAM_API_KEY").toByteArray().trimmed();
        Reply reply{};
        reply.code = picasso_steam_request(bytes.data(), key.data(), &reply.data,
                                            reinterpret_cast<void *>(&receive));
        return reply;
    }));
}

void SteamController::login() {
    if (endpoint.isEmpty() || signedIn() || waiting()) return;
    quint32 random[8];
    QRandomGenerator::system()->fillRange(random);
    nonce = QByteArray(reinterpret_cast<const char *>(random), sizeof random).toHex();
    deadline.start(240000);
    notice = tr("Подтвердите вход в браузере…");
    emit stateChanged();
    request({{"op","begin"},{"server",endpoint},{"state",nonce}}, [this, current = nonce](int code, auto data) {
        if (current != nonce) return;
        if (code || !QDesktopServices::openUrl(QUrl(data.object()["url"].toString()))) {
            cancel();
            notice = tr("Не удалось открыть браузер.");
            emit stateChanged();
            return;
        }
        poll();
    });
}

void SteamController::poll() {
    request({{"op","poll"},{"server",endpoint},{"state",nonce}}, [this, current = nonce](int code, auto data) {
        if (current != nonce) return;
        if (code || data.object().isEmpty()) {
            notice = code ? tr("Сервер недоступен. Повторяем запрос…") : tr("Подтвердите вход в браузере…");
            emit stateChanged();
            QTimer::singleShot(1500, this, [this,current] { if (nonce == current) poll(); });
            return;
        }
        deadline.stop();
        nonce.clear();
        session = data.object();
        const auto bytes = data.toJson(QJsonDocument::Compact);
        notice = keychain(endpoint, &bytes).isEmpty() ? tr("Не удалось сохранить сеанс.") : QString();
        identity();
    });
}

void SteamController::cancel() {
    nonce.clear();
    deadline.stop();
    notice.clear();
    emit stateChanged();
}

void SteamController::logout() {
    if (!signedIn()) return;
    const auto old = session;
    session = {};
    const QByteArray empty;
    notice = keychain(endpoint, &empty).isEmpty() ? tr("Не удалось удалить сеанс из хранилища.") : QString();
    identity();
    request({{"op","logout"},{"server",endpoint},{"token",old["token"]}}, [](int, auto){});
}

void SteamController::profile(QString query) {
    request({{"op","profile"},{"query",query}}, [this, serial = ++profileSerial](int code, auto data) {
        if (serial != profileSerial) return;
        emit profileReady(data.object().toVariantMap(), code == 2 ? tr("Профиль не найден.") :
            code ? tr("Не удалось получить профиль. Проверьте ключ Steam и сеть.") : QString());
    });
}

void SteamController::background(QString id) {
    request({{"op","background"},{"id",id}}, [this,id](int, auto data) {
        emit backgroundReady(id, data.object()["image"].toString());
    });
}

void SteamController::friends() {
    request({{"op","friends"},{"id",account()}}, [this, serial = ++friendsSerial](int code, auto data) {
        if (serial == friendsSerial) emit friendsReady(data.array().toVariantList(),
            code ? tr("Список друзей закрыт или недоступен.") : QString());
    });
}

void SteamController::store(int id, QString country, QString language) {
    const auto serial = ++storeSerial;
    request({{"op","store"},{"id",id},{"country",country},{"language",language}}, [this,id,serial](int code, auto data) {
        if (serial == storeSerial) emit storeReady(id, data.object().toVariantMap(),
            code ? tr("Данные магазина недоступны.") : QString());
    });
    request({{"op","proton"},{"id",id}}, [this,id,serial](int, auto data) {
        if (serial == storeSerial) emit protonReady(id, data.object()["tier"].toString());
    });
}
