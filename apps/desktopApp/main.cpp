#include "MessagingController.h"
#include "ProfileController.h"
#include "SteamController.h"
#include "SteamLibrary.h"
#include <QGuiApplication>
#include <QQmlApplicationEngine>

int main(int argc, char **argv) {
    QGuiApplication app(argc, argv);
    if (picasso_abi_version() != 1) return 1;
    SteamController steam;
    MessagingController messaging(steam);
    SteamLibrary library(steam.account());
    QQmlApplicationEngine engine;
    engine.setInitialProperties({{"messaging", QVariant::fromValue<QObject *>(&messaging)},{"steam", QVariant::fromValue<QObject *>(&steam)},{"library", QVariant::fromValue<QObject *>(&library)}});
    engine.load(QUrl("qrc:/Main.qml"));
    if (engine.rootObjects().isEmpty()) return 2;
    library.refresh();
    return app.exec();
}
