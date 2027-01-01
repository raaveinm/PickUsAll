import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

Item {
    required property var hub
    readonly property var person: hub.profile === 0 ? hub.owner : hub.visitor
    property string backgroundUrl: ""
    function updateBackground() {
        backgroundUrl = ""
        if (visible && person.id) hub.steam.background(person.id)
    }
    onVisibleChanged: Qt.callLater(updateBackground)
    onPersonChanged: Qt.callLater(updateBackground)
    Connections {
        target: hub.steam
        function onBackgroundReady(id,image) {
            if (id === person.id) backgroundUrl = image
        }
    }
    ColumnLayout {
        anchors.fill: parent
        anchors.margins: 30
        spacing: 18
        Rectangle {
            Layout.fillWidth: true
            implicitHeight: 160
            radius: 20
            gradient: Gradient {
                orientation: Gradient.Horizontal
                GradientStop { position: 0; color: Qt.darker(person.color,1.7) }
                GradientStop { position: 1; color: "#21252f" }
            }
            Image {
                anchors.fill: parent
                source: backgroundUrl
                opacity: 0.36
                fillMode: Image.PreserveAspectCrop
                clip: true
            }
            RowLayout {
                anchors.fill: parent
                anchors.margins: 28
                spacing: 20
                Portrait { person: hub.profile === 0 ? hub.owner : hub.visitor; implicitHeight: 96; implicitWidth: 96 }
                ColumnLayout {
                    Layout.fillWidth: true
                    Label { text: person.name; textFormat: Text.PlainText; Layout.fillWidth: true; elide: Text.ElideRight; font.bold: true; font.pixelSize: 26 }
                    Label { text: person.subtitle || "Steam"; textFormat: Text.PlainText; Layout.fillWidth: true; elide: Text.ElideRight; color: "#adf0d9" }
                    Label { visible: !person.group; text: person.id || ""; color: "#c3c7da" }
                }
                ActionChip { primary: true; text: "Библиотека"; onClicked: hub.browse(person) }
                ActionChip {
                    visible: hub.profile < 0 && hub.steam.signedIn
                    property var contact: hub.contact(person.id)
                    text: contact ? "Написать" : "Добавить контакт"
                    enabled: !contact || contact.level !== "imposter"
                    onClicked: hub.action(contact ? "dm" : "request",{id: person.id})
                }
            }
        }
        RowLayout {
            ActionChip { text: "Профиль Steam ↗"; onClicked: Qt.openUrlExternally("https://steamcommunity.com/profiles/" + person.id) }
            Label { text: person.country || ""; color: "#b2baca" }
        }
        Label { visible: hub.profile === 0; text: hub.steam.signedIn ? "Сеанс Picasso" : "Гостевой просмотр · войдите для загрузки своей библиотеки"; font.pixelSize: 17 }
        AccountBar { visible: hub.profile === 0; Layout.fillWidth: true; steam: hub.steam }
        Item { Layout.fillHeight: true }
    }
}
