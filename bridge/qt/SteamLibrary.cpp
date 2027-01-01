#include "SteamLibrary.h"
#include <QFutureWatcher>
#include <QSettings>
#include <QtConcurrentRun>
#ifdef _WIN32
#include "picasso_api.h"
#else
#include "libpicasso_api.h"
#endif

namespace {
struct Game {
    int id;
    QString name;
    int minutes;
    int lastPlayed;
    QString icon;
};

struct LibraryResult {
    int status;
    QList<Game> rows;
};

void collectGame(void *context, int id, const char *name, int minutes, int lastPlayed, const char *icon) {
    static_cast<QList<Game> *>(context)->append(
        Game{id, QString::fromUtf8(name), minutes, lastPlayed, QString::fromUtf8(icon)});
}
}

SteamLibrary::SteamLibrary(QString steamId, QObject *parent)
    : QSortFilterProxyModel(parent), account(std::move(steamId)) {
    games.setItemRoleNames({{AppId, "appId"}, {Name, "gameName"}, {Minutes, "minutes"},
                            {LastPlayed, "lastPlayed"}, {Icon, "iconHash"}});
    setSourceModel(&games);
    setFilterRole(Name);
    setFilterCaseSensitivity(Qt::CaseInsensitive);
    orderBy(0);
}

void SteamLibrary::orderBy(int index) {
    setSortRole(index == 1 ? Minutes : index == 2 ? LastPlayed : Name);
    sort(0, index == 0 ? Qt::AscendingOrder : Qt::DescendingOrder);
}

void SteamLibrary::showAccount(QString id) {
    ++generation;
    pending = false;
    games.removeRows(0, games.rowCount());
    account = id;
    refresh();
}

void SteamLibrary::refresh() {
    if (pending) return;
    auto key = qEnvironmentVariable("STEAM_API_KEY").trimmed();
    if (key.isEmpty()) {
        QSettings local(PICASSO_PROPERTIES, QSettings::IniFormat);
        key = local.value("STEAM_API_KEY").toString().trimmed();
    }
    pending = true;
    message.clear();
    emit stateChanged();

    auto *watcher = new QFutureWatcher<LibraryResult>(this);
    connect(watcher, &QFutureWatcher<LibraryResult>::finished, this, [this, watcher, serial = generation] {
        const auto result = watcher->result();
        watcher->deleteLater();
        if (serial != generation) return;
        switch (result.status) {
        case 0:
            setDynamicSortFilter(false);
            games.removeRows(0, games.rowCount());
            for (const Game &game : result.rows) {
                auto *row = new QStandardItem;
                row->setData(game.id, AppId);
                row->setData(game.name, Name);
                row->setData(game.minutes, Minutes);
                row->setData(game.lastPlayed, LastPlayed);
                row->setData(game.icon, Icon);
                games.appendRow(row);
            }
            setDynamicSortFilter(true);
            invalidate();
            break;
        case 1:
            message = tr("Проверьте Steam ID и STEAM_API_KEY в local.properties или окружении.");
            break;
        case 2:
            message = tr("Steam отклонил запрос. Проверьте ключ API и доступ к профилю.");
            break;
        case 3:
            message = tr("Steam не открыл библиотеку. Проверьте приватность сведений об играх.");
            break;
        default:
            message = tr("Не удалось загрузить библиотеку Steam. Повторите запрос.");
        }
        pending = false;
        qInfo() << "KMP library status:" << result.status << "games:" << result.rows.size();
        emit stateChanged();
    });
    // Only value copies cross the thread boundary. The worker never accesses the model.
    watcher->setFuture(QtConcurrent::run([id = account.toUtf8(), token = key.toUtf8()]() mutable {
        LibraryResult result{};
        result.status = picasso_load_library(id.data(), token.data(), &result.rows,
                                             reinterpret_cast<void *>(&collectGame));
        return result;
    }));
}
