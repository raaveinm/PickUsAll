#include "ProfileController.h"
#include <QCoreApplication>
#include <QQmlComponent>
#include <QQmlEngine>
#include <memory>

int main(int argc, char **argv) {
    QCoreApplication app(argc, argv);
    ProfileController profiles;
    QQmlEngine engine;
    QQmlComponent component(&engine);
    component.setData(R"(
        import QtQml
        QtObject {
            required property QtObject profiles
            readonly property string result: profiles.numericId("76561198000000043")
        }
    )", QUrl());
    std::unique_ptr<QObject> object(component.createWithInitialProperties(
        {{"profiles", QVariant::fromValue<QObject *>(&profiles)}}));
    if (!object) {
        qWarning() << component.errors();
        return 1;
    }
    return object->property("result").toString() == "76561198000000043" ? 0 : 2;
}
