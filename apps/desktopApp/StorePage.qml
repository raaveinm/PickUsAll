import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import "SteamAssets.js" as Assets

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
    property var entry: ({})
    property string tier: ""
    property string failure: ""
    property bool loading: false
    property int loadedId: 0
    function load() {
        if (!visible || !hub || !game.id || loadedId === game.id) return
        loadedId = game.id
        contentY = 0
        entry = {}
        hub.slides = []
        failure = ""
        tier = ""
        loading = true
        hub.steam.store(game.id,region.currentText,language.currentIndex ? "english" : "russian")
    }
    function reload() { loadedId = 0; load() }
    onGameChanged: Qt.callLater(load)
    onVisibleChanged: Qt.callLater(load)
    Connections {
        target: store.hub.steam
        function onIdentityChanged() { store.loadedId = 0 }
        function onStoreReady(id,data,error) {
            if (store.game.id !== id) return
            store.entry = data
            store.loading = false
            store.failure = error
            store.hub.slides = data.slides || []
        }
        function onProtonReady(id,rating) {
            if (store.game.id === id) store.tier = rating
        }
    }
    ColumnLayout {
        id: details
        x: 30; y: 30
        width: store.width - 60
        spacing: 20
        RowLayout {
            Label { Layout.fillWidth: true; text: store.loading ? "Загрузка Steam Store…" : store.failure || "Steam Store"; color: "#b6bcd2" }
            ComboBox { id: language; model: ["Русский","English"]; onActivated: store.reload() }
            ComboBox { id: region; model: ["US","RU","KZ","DE","GB","TR","UA","PL","CA","JP"]; onActivated: store.reload() }
            ActionChip { text: "Обновить"; onClicked: store.reload() }
        }
        RowLayout {
            spacing: 26
            Rectangle {
                Layout.fillWidth: true
                Layout.preferredHeight: width * 0.5
                color: "#232734"
                clip: true
                Image {
                    anchors.fill: parent
                    source: store.visible ? (store.entry.header || Assets.art(game.id,"header")) : ""
                    fillMode: Image.PreserveAspectCrop
                }
                TapHandler { onTapped: if (store.hub.slides.length) store.preview(0) }
                HoverHandler { cursorShape: Qt.PointingHandCursor }
            }
            ColumnLayout {
                Layout.preferredWidth: Math.min(390,store.width*0.39)
                Layout.maximumWidth: Layout.preferredWidth
                spacing: 12
                Label { text: store.entry.categories || "Библиотека Steam"; Layout.fillWidth: true; wrapMode: Text.Wrap; textFormat: Text.PlainText; color: "#c2b4ff" }
                Label { text: store.entry.name || game.name; textFormat: Text.PlainText; Layout.fillWidth: true; font.pixelSize: 28; font.bold: true; wrapMode: Text.Wrap }
                Label { Layout.fillWidth: true; wrapMode: Text.Wrap; text: [store.entry.date,store.entry.price,store.entry.platforms].filter(v => !!v).join("   ·   "); color: "#b2baca" }
                Label { visible: !!store.entry.about; textFormat: Text.PlainText; text: store.entry.about || ""; Layout.fillWidth: true; wrapMode: Text.Wrap; font.pixelSize: 15; lineHeight: 1.25 }
                Label { text: "В игре  ·  " + Math.floor(game.minutes/60) + " ч " + game.minutes%60 + " мин"; color: "#acdfd0" }
                Label { visible: !!store.tier; text: "ProtonDB  ·  " + store.tier; color: "#c7baff" }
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
            ActionChip { text: "Страница Steam"; onClicked: Qt.openUrlExternally("https://store.steampowered.com/app/" + store.game.id + "/") }
        }
        GridLayout {
            columns: 3
            columnSpacing: 14
            rowSpacing: 14
            Layout.fillWidth: true
            Repeater {
                model: store.visible ? (store.entry.thumbnails || []) : []
                Image {
                    required property int index
                    required property string modelData
                    Layout.fillWidth: true
                    Layout.preferredWidth: (store.width - 88)/3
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
