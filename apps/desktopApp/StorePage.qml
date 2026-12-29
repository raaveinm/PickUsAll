import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import "Mock.js" as Mock

Flickable {
    id: store
    required property var hub
    signal preview(int index)
    readonly property var game: hub.game
    readonly property bool queued: hub.queue.some(g => g.id === game.id)
    contentWidth: width
    contentHeight: details.implicitHeight + 60
    clip: true
    ScrollBar.vertical: ScrollBar {}
    onGameChanged: contentY = 0
    ColumnLayout {
        id: details
        x: 30; y: 30
        width: store.width - 60
        spacing: 20
        RowLayout {
            spacing: 26
            Rectangle {
                Layout.fillWidth: true
                Layout.preferredHeight: width * 0.5
                color: "#232734"
                clip: true
                Image {
                    anchors.fill: parent
                    source: store.visible ? Mock.art(game.id,"header") : ""
                    fillMode: Image.PreserveAspectCrop
                }
                TapHandler { onTapped: store.preview(0) }
                HoverHandler { cursorShape: Qt.PointingHandCursor }
            }
            ColumnLayout {
                Layout.preferredWidth: Math.min(390,store.width*0.39)
                Layout.maximumWidth: Layout.preferredWidth
                spacing: 12
                Label { text: game.genre || "Библиотека Steam"; color: "#c2b4ff" }
                Label { text: game.name; Layout.fillWidth: true; font.pixelSize: 28; font.bold: true; wrapMode: Text.Wrap }
                Label { text: game.studio || "App ID  " + game.id; color: "#b2baca" }
                Label { text: game.about || "Подробное описание игры пока недоступно."; Layout.fillWidth: true; wrapMode: Text.Wrap; font.pixelSize: 15; lineHeight: 1.25 }
                Label { text: "В игре  ·  " + Math.floor(game.minutes/60) + " ч " + game.minutes%60 + " мин"; color: "#acdfd0" }
                ActionChip {
                    text: store.queued ? "Открыть очередь →" : "+ Добавить в очередь"
                    primary: true
                    onClicked: {
                        if (store.queued) hub.go(1)
                        else hub.queue = hub.queue.concat([game])
                    }
                }
            }
        }
        RowLayout {
            Label { text: "Галерея"; font.pixelSize: 22; font.bold: true; Layout.fillWidth: true }
            ActionChip { text: "Страница Steam"; onClicked: hub.webPreview(false) }
        }
        RowLayout {
            spacing: 14
            Repeater {
                model: store.visible ? Mock.gallery(game.id) : []
                Image {
                    required property int index
                    required property string modelData
                    Layout.fillWidth: true
                    Layout.preferredWidth: 1
                    Layout.preferredHeight: Math.min(240,width*0.56)
                    fillMode: Image.PreserveAspectCrop
                    clip: true
                    source: modelData
                    TapHandler { onTapped: store.preview(index) }
                    HoverHandler { cursorShape: Qt.PointingHandCursor }
                }
            }
        }
    }
}
