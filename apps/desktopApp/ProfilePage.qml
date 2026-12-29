import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import "Mock.js" as Mock

Item {
    required property var hub
    readonly property var person: Mock.people[hub.profile]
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
            RowLayout {
                anchors.fill: parent
                anchors.margins: 28
                spacing: 20
                Portrait { person: Mock.people[hub.profile]; implicitHeight: 96; implicitWidth: 96 }
                ColumnLayout {
                    Layout.fillWidth: true
                    Label { text: person.name; font.bold: true; font.pixelSize: 26 }
                    Label { text: person.subtitle; color: "#adf0d9" }
                    Label { visible: !person.group; text: hub.profile ? "7656119800000000" + hub.profile : "76561198966516520"; color: "#c3c7da" }
                }
                ActionChip { visible: hub.profile === 0; text: "Вход через Steam"; onClicked: hub.webPreview(true) }
                ActionChip { visible: hub.profile !== 0 && !person.group; text: "Позвонить"; onClicked: hub.call(hub.profile) }
                ActionChip { primary: true; text: hub.profile ? "Открыть чат" : "Настройки"; onClicked: hub.profile ? hub.chat(hub.profile) : hub.go(4) }
            }
        }
        Label { text: person.group ? "Участники" : "Любимые игры"; font.pixelSize: 22; font.bold: true }
        ListView {
            Layout.fillWidth: true
            Layout.fillHeight: true
            clip: true
            visible: person.group === true
            model: 4
            spacing: 6
            delegate: PeopleRow {
                required property int index
                who: index
                width: ListView.view.width
                onChosen: hub.showProfile(who)
            }
        }
        RowLayout {
            visible: !person.group
            Layout.fillHeight: true
            spacing: 16
            Repeater {
                model: Mock.games
                ColumnLayout {
                    required property var modelData
                    Layout.fillWidth: true
                    Layout.preferredWidth: 1
                    Layout.alignment: Qt.AlignTop
                    Image {
                        Layout.fillWidth: true
                        Layout.preferredHeight: width * 0.46
                        fillMode: Image.PreserveAspectCrop
                        clip: true
                        source: Mock.art(modelData.id,"header")
                        TapHandler { onTapped: hub.openGame(modelData) }
                        HoverHandler { cursorShape: Qt.PointingHandCursor }
                    }
                    Label { text: modelData.name; font.pixelSize: 17; font.bold: true }
                    Label { text: Math.floor(modelData.minutes / 60) + " ч"; color: "#aab1c4" }
                }
            }
        }
    }
}
