#pragma once
#include <QObject>
#include <QJsonObject>
#include <QTimer>
#include <functional>

class SteamController final : public QObject {
    Q_OBJECT
    Q_PROPERTY(QString server READ server NOTIFY stateChanged)
    Q_PROPERTY(QString account READ account NOTIFY stateChanged)
    Q_PROPERTY(QString status READ status NOTIFY stateChanged)
    Q_PROPERTY(bool signedIn READ signedIn NOTIFY stateChanged)
    Q_PROPERTY(bool waiting READ waiting NOTIFY stateChanged)
public:
    explicit SteamController(QObject *parent = nullptr);
    QString server() const { return endpoint; }
    QString account() const { return signedIn() ? session["id"].toString() : QStringLiteral("76561198966516520"); }
    QString status() const { return notice; }
    bool signedIn() const { return !session.isEmpty(); }
    bool waiting() const { return !nonce.isEmpty(); }
    Q_INVOKABLE bool selectServer(QString address);
    Q_INVOKABLE void login();
    Q_INVOKABLE void cancel();
    Q_INVOKABLE void logout();
    Q_INVOKABLE void profile(QString query);
    Q_INVOKABLE void background(QString id);
    Q_INVOKABLE void friends();
    Q_INVOKABLE void store(int id, QString country, QString language);
signals:
    void stateChanged();
    void identityChanged();
    void profileReady(QVariantMap person, QString error);
    void backgroundReady(QString id, QString image);
    void friendsReady(QVariantList people, QString error);
    void storeReady(int id, QVariantMap data, QString error);
    void protonReady(int id, QString tier);
private:
    friend class MessagingController;
    using Handler = std::function<void(int, QJsonDocument)>;
    void request(QJsonObject input, Handler handler);
    void poll();
    void restore();
    void identity();
    QString endpoint, nonce, notice;
    QJsonObject session;
    QTimer deadline, expiry;
    quint64 profileSerial = 0, friendsSerial = 0, storeSerial = 0;
};
