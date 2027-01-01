import QtQuick
Rectangle {
    required property var person
    implicitWidth: 44
    implicitHeight: 44
    color: person.color || "#675da3"
    radius: width * 0.32
    Text {
        anchors.centerIn: parent
        font.pixelSize: parent.width * 0.4
        font.bold: true
        color: "white"
        text: (parent.person.name || "?").slice(0, 1).toUpperCase()
    }
    Image {
        anchors.fill: parent
        source: parent.person.avatar || (parent.person.hash ? "https://avatars.steamstatic.com/" + parent.person.hash + "_full.jpg" : "")
    }
}
