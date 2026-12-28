#include "ProfileController.h"
#include "SteamLibrary.h"
#include <QGuiApplication>
#include <QQmlApplicationEngine>

int main(int argc, char **argv) {
    QGuiApplication app(argc, argv);
    if (picasso_abi_version() != 1) return 1;
    ProfileController profiles;
    SteamLibrary library(profiles.numericId("76561198966516520"));
    QQmlApplicationEngine engine;
    engine.setInitialProperties({{"library", QVariant::fromValue<QObject *>(&library)}});
    engine.load(QUrl("qrc:/Main.qml"));
    if (engine.rootObjects().isEmpty()) return 2;
    library.refresh();
    return app.exec();
}
