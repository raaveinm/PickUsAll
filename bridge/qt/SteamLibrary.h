#pragma once

#include <QSortFilterProxyModel>
#include <QStandardItemModel>

class SteamLibrary final : public QSortFilterProxyModel {
    Q_OBJECT
    Q_PROPERTY(bool loading READ loading NOTIFY stateChanged)
    Q_PROPERTY(QString error READ error NOTIFY stateChanged)
    Q_PROPERTY(int total READ total NOTIFY stateChanged)

public:
    explicit SteamLibrary(QString steamId, QObject *parent = nullptr);
    bool loading() const { return pending; }
    QString error() const { return message; }
    int total() const { return games.rowCount(); }
    Q_INVOKABLE void refresh();
    Q_INVOKABLE void showAccount(QString id);
    Q_INVOKABLE void orderBy(int index);
    Q_INVOKABLE void search(const QString &text) { setFilterFixedString(text); }

signals:
    void stateChanged();

private:
    enum Role { AppId = Qt::UserRole + 1, Name, Minutes, LastPlayed, Icon };
    QString account;
    QStandardItemModel games;
    quint64 generation = 0;
    bool pending = false;
    QString message;
};
