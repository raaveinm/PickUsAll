#include "MessagingController.h"
#include <QClipboard>
#include <QGuiApplication>
#include "SteamController.h"
#include "ProfileController.h"
#include <QCryptographicHash>
#include <QDir>
#include <QJsonDocument>
#include <QSettings>
#include <QStandardPaths>

MessagingController::MessagingController(SteamController &auth) : steam(auth) {
    worker.setMaxThreadCount(1);
    connect(&steam, &SteamController::identityChanged, this, &MessagingController::reconnect);
    reconnect();
}

MessagingController::~MessagingController() {
    ++generation;
    worker.clear();
    worker.waitForDone();
#ifndef Q_OS_WIN
    picasso_messaging_close(handle);
#endif
}

void MessagingController::Receiver::deliver(void *context, const char *payload) {
    auto *receiver = static_cast<Receiver *>(context);
    const auto event = QJsonDocument::fromJson(payload).object();
    auto *target = receiver->target;
    QMetaObject::invokeMethod(target, [target, event, serial = receiver->serial] {
        if (target->generation == serial)
            target->receive(event["type"].toString(), event["value"].toVariant());
    }, Qt::QueuedConnection);
}

void MessagingController::receive(QString type, QVariant data) {
    if (type == "rejected") {
        steam.logout();
        return;
    }
    if (type == "open") {
        emit opened(data.toString());
        return;
    }
    if (type == "error") {
        emit completed("", data.toString(), {});
        return;
    }
    values.insert(type, data);
    emit changed();
}

void MessagingController::reconnect() {
    const auto serial = ++generation;
    worker.clear();
    values.clear();
    values.insert("connection", steam.signedIn() ? "CONNECTING" : "GUEST");
    emit reset();
    emit changed();
#ifdef Q_OS_WIN
    if (steam.signedIn()) receive("connection", "UNSUPPORTED");
#else
    QJsonObject config;
    if (steam.signedIn()) {
        auto key = qEnvironmentVariable("STEAM_API_KEY").trimmed();
        if (key.isEmpty()) key = QSettings(PICASSO_PROPERTIES, QSettings::IniFormat)
            .value("STEAM_API_KEY").toString().trimmed();
        const auto server = QCryptographicHash::hash(steam.server().toUtf8(), QCryptographicHash::Sha256).toHex();
        const auto dir = QStandardPaths::writableLocation(QStandardPaths::AppLocalDataLocation)
            + "/messages/" + server;
        if (QDir().mkpath(dir))
            config = {{"server", steam.server()}, {"account", steam.account()}, {"key", key},
                      {"token", steam.session["token"]}, {"path", dir + "/" + steam.account() + ".db"}};
        else receive("connection", "ERROR");
    }
    worker.start([this, serial, config] {
        picasso_messaging_close(handle);
        handle = nullptr;
        if (generation != serial || config.isEmpty()) return;
        receiver.serial = serial;
        auto input = QJsonDocument(config).toJson(QJsonDocument::Compact);
        handle = picasso_messaging_open(input.data(), &receiver, reinterpret_cast<void *>(&Receiver::deliver));
        if (!handle) Receiver::deliver(&receiver, R"({"type":"connection","value":"ERROR"})");
    });
#endif
}

static void captureResult(void *context, const char *status) {
    *static_cast<QString *>(context) = QString::fromUtf8(status);
}

void MessagingController::copyText(const QString &text) {
    QGuiApplication::clipboard()->setText(text);
}

void MessagingController::submit(QString op, QVariantMap args) {
    if (!steam.signedIn()) return;
#ifndef Q_OS_WIN
    const auto serial = generation.load();
    worker.start([this, op, args, serial] {
        if (serial != generation) return;
        auto object = QJsonObject::fromVariantMap(args);
        object.insert("op", op);
        auto input = QJsonDocument(object).toJson(QJsonDocument::Compact);
        QString result = "FAILED";
        if (handle) picasso_messaging_command(handle, input.data(), &result, reinterpret_cast<void *>(&captureResult));
        QMetaObject::invokeMethod(this, [this, serial, op, args, result] {
            if (serial == generation) emit completed(op, result, args);
        }, Qt::QueuedConnection);
    });
#endif
}
