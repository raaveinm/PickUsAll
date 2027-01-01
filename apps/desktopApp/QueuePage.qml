import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import "SteamAssets.js" as Assets

Item {
    id: queuePage
    required property var hub
    function move(i, delta) {
        const next = hub.queue.slice()
        const game = next.splice(i,1)[0]
        if (delta) next.splice(i+delta,0,game)
        hub.queue = next
    }
    ColumnLayout {
        anchors.fill: parent
        anchors.margins: 30
        spacing: 18
        RowLayout {
            Label { text: "Очередь игр"; font.pixelSize: 30; font.bold: true; Layout.fillWidth: true }
            ActionChip { text: "+ Из библиотеки"; primary: true; onClicked: hub.go(0) }
        }
        ListView {
            id: list
            Layout.fillHeight: true
            Layout.fillWidth: true
            model: hub.queue
            spacing: 12
            clip: true
            Label { anchors.centerIn: parent; visible: !list.count; text: "Выберите игру в библиотеке и добавьте её в очередь." }
            delegate: Rectangle {
                id: row
                required property int index
                required property var modelData
                width: list.width
                height: 124
                color: index ? "#1e212a" : "#2e2942"
                radius: 18
                RowLayout {
                    anchors.fill: parent
                    anchors.margins: 14
                    spacing: 16
                    Label { text: row.index+1; font.pixelSize: 20; color: "#c3b7ff"; Layout.preferredWidth: 30; horizontalAlignment: Text.AlignHCenter }
                    Image {
                        Layout.preferredWidth: 192
                        Layout.preferredHeight: 90
                        source: Assets.art(row.modelData.id,"header")
                        fillMode: Image.PreserveAspectCrop
                        clip: true
                    }
                    ColumnLayout {
                        Layout.fillWidth: true
                        Label { text: row.index ? "В очереди" : "Следующая игра"; color: "#baaff5" }
                        Label { text: row.modelData.name; font.pixelSize: 19; font.bold: true; elide: Text.ElideRight; Layout.fillWidth: true }
                        TapHandler { onTapped: hub.openGame(row.modelData) }
                        HoverHandler { cursorShape: Qt.PointingHandCursor }
                    }
                    ActionChip { text: "↑"; enabled: row.index > 0; onClicked: queuePage.move(row.index,-1) }
                    ActionChip { text: "↓"; enabled: row.index < list.count-1; onClicked: queuePage.move(row.index,1) }
                    ActionChip { text: "Убрать"; danger: true; onClicked: queuePage.move(row.index,0) }
                }
            }
        }
    }
}
