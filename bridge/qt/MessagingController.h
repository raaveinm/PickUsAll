#pragma once
#include <QObject>
#include <QThreadPool>
#include <QVariantMap>
#include <atomic>

class SteamController;

class MessagingController final : public QObject {
    Q_OBJECT
    Q_PROPERTY(QVariantMap state READ state NOTIFY changed)
public:
    explicit MessagingController(SteamController &auth);
    ~MessagingController() override;
    QVariantMap state() const { return values; }
    Q_INVOKABLE void copyText(const QString &text);
    Q_INVOKABLE void submit(QString op, QVariantMap args);
signals:
    void changed();
    void reset();
    void opened(QString id);
    void completed(QString op, QString result, QVariantMap args);
private:
    void reconnect();
    void receive(QString type, QVariant data);
    SteamController &steam;
    QVariantMap values;
    QThreadPool worker;
    std::atomic<quint64> generation{0};
    // Owned by the single worker, including callback lifetime.
    struct Receiver {
        MessagingController *target;
        quint64 serial;
        static void deliver(void *context, const char *payload);
    } receiver{this, 0};
    void *handle = nullptr;
};
