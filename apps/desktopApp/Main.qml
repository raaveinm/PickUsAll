import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import "Mock.js" as Mock

ApplicationWindow {
    id: shell
    required property QtObject library
    visible: true
    width: 1220
    height: 820
    minimumWidth: 820
    minimumHeight: 550
    title: "Picasso"
    color: "#111318"
    palette.window: "#23272f"
    palette.base: "#23272f"
    palette.button: "#23272f"
    palette.text: "#f4f5fa"
    palette.buttonText: "#f4f5fa"
    palette.windowText: "#f4f5fa"
    palette.highlight: "#62589b"
    palette.highlightedText: "white"
    palette.placeholderText: "#a3a9b9"

    property int page: 0
    property var history: []
    property int peer: 1
    property int profile: 0
    property var game: Mock.games[0]
    property var queue: Mock.games.slice()
    property var contacts: [1,2,3]
    property var pending: [5]
    property var threads: Mock.threads
    property int callPeer: -1
    function go(next) {
        if (next === page) return
        history = history.concat([{page,peer,profile,game}]).slice(-40)
        page = next
    }
    function back() {
        if (!history.length) return
        const last = history[history.length-1]
        history = history.slice(0,-1)
        peer = last.peer
        profile = last.profile
        game = last.game
        page = last.page
    }
    function openGame(g) {
        go(5)
        game = Mock.games.find(x => x.id === g.id) || g
    }
    function chat(i) { go(2); peer = i }
    function showProfile(i) { go(6); profile = i }
    function call(i, incoming = false) {
        callPeer = i
        phone.incoming = incoming
        phone.open()
    }
    function webPreview(login) {
        browser.login = login
        browser.open()
    }
    Shortcut { sequence: "Alt+Left"; onActivated: shell.back() }
    Shortcut { sequence: "Escape"; enabled: !phone.opened && !gallery.opened && !browser.opened; onActivated: shell.back() }
    ColumnLayout {
        anchors.fill: parent
        spacing: 0
        Rectangle {
            Layout.fillWidth: true
            implicitHeight: 72
            color: "#191c23"
            RowLayout {
                anchors.fill: parent
                anchors.leftMargin: 22
                anchors.rightMargin: 22
                spacing: 8
                ActionChip { text: "←"; enabled: shell.history.length > 0; onClicked: shell.back() }
                Label { visible: shell.width >= 960; text: "Picasso"; font.pixelSize: 22; font.bold: true; Layout.leftMargin: 6 }
                Item { Layout.fillWidth: true }
                Repeater {
                    model: ["Библиотека","Очередь","Чаты","Друзья","Настройки"]
                    ActionChip {
                        required property int index
                        required property string modelData
                        text: modelData
                        active: shell.page === index
                        onClicked: shell.go(index)
                    }
                }
                Item { Layout.fillWidth: true }
                Label { visible: shell.width > 1040; text: "raaveinm"; font.weight: Font.Medium }
                Portrait {
                    person: Mock.people[0]
                    TapHandler { onTapped: shell.showProfile(0) }
                    HoverHandler { cursorShape: Qt.PointingHandCursor }
                }
            }
        }
        StackLayout {
            Layout.fillWidth: true
            Layout.fillHeight: true
            currentIndex: shell.page
            LibraryPage { hub: shell }
            QueuePage { hub: shell }
            ChatPage { hub: shell }
            FriendsPage { hub: shell }
            SettingsPage {}
            StorePage { hub: shell; onPreview: index => { gallery.current = index; gallery.open() } }
            ProfilePage { hub: shell }
        }
    }
    Popup {
        id: phone
        anchors.centerIn: parent
        modal: true
        padding: 32
        property bool incoming: false
        property bool muted: false
        onOpened: muted = false
        background: Rectangle { radius: 22; color: "#242732" }
        ColumnLayout {
            spacing: 18
            Portrait { person: Mock.people[Math.max(0,shell.callPeer)]; Layout.alignment: Qt.AlignHCenter; implicitWidth: 86; implicitHeight: 86 }
            Label { text: Mock.people[Math.max(0,shell.callPeer)].name; font.pixelSize: 24; Layout.alignment: Qt.AlignHCenter }
            Label { text: phone.incoming ? "Входящий звонок · демо" : "Голосовой вызов · демо"; color: "#b4b8cc"; Layout.alignment: Qt.AlignHCenter }
            Row {
                spacing: 10
                ActionChip { visible: phone.incoming; text: "Принять"; primary: true; onClicked: phone.incoming = false }
                ActionChip { visible: !phone.incoming; text: phone.muted ? "Включить микрофон" : "Выключить микрофон"; onClicked: phone.muted = !phone.muted }
                ActionChip { text: phone.incoming ? "Отклонить" : "Завершить"; danger: true; onClicked: phone.close() }
            }
        }
    }
    Popup {
        id: browser
        property bool login: false
        anchors.centerIn: parent
        width: 550
        modal: true
        padding: 24
        background: Rectangle { radius: 18; color: "#212530" }
        ColumnLayout {
            spacing: 16
            RowLayout {
                Label { text: browser.login ? "Вход через Steam" : "Страница игры"; font.pixelSize: 22; font.bold: true; Layout.fillWidth: true }
                ActionChip { text: "Закрыть"; onClicked: browser.close() }
            }
            Label { text: browser.login ? "steamcommunity.com" : "store.steampowered.com/app/" + shell.game.id; color: "#a9bae4" }
            Label { text: "Демонстрация · Страница не загружается"; color: "#b3b6cc" }
            PeopleRow { visible: browser.login; who: 0; Layout.fillWidth: true; onChosen: browser.close() }
            Image {
                visible: !browser.login
                Layout.fillWidth: true
                Layout.preferredHeight: 220
                fillMode: Image.PreserveAspectFit
                source: browser.opened && !browser.login ? Mock.art(shell.game.id,"header") : ""
            }
            ActionChip { visible: browser.login; text: "Продолжить как raaveinm"; primary: true; onClicked: browser.close() }
        }
    }
    Popup {
        id: gallery
        width: shell.width
        height: shell.height
        modal: true
        property int current: 0
        readonly property var slides: Mock.gallery(shell.game.id)
        background: Rectangle { color: "#090a10" }
        Image { anchors.fill: parent; anchors.margins: 56; source: gallery.opened ? gallery.slides[gallery.current] : ""; fillMode: Image.PreserveAspectFit }
        ActionChip { anchors.right: parent.right; text: "Закрыть"; onClicked: gallery.close() }
        ActionChip { anchors.verticalCenter: parent.verticalCenter; text: "←"; onClicked: gallery.current = (gallery.current + gallery.slides.length - 1) % gallery.slides.length }
        ActionChip { anchors.right: parent.right; anchors.verticalCenter: parent.verticalCenter; text: "→"; onClicked: gallery.current = (gallery.current + 1) % gallery.slides.length }
    }
}
