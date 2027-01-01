import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

ApplicationWindow {
    id: shell
    required property QtObject library
    required property QtObject steam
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
    required property QtObject messaging
    property string peer: ""
    readonly property var social: messaging.state
    readonly property var threads: social.threads || []
    readonly property var contacts: social.contacts || []
    readonly property var pending: social.incoming || []
    readonly property var invites: social.invites || []
    readonly property var groups: threads.filter(t => t.group)
    readonly property string connection: ({GUEST:"Войдите через Steam для общения", CONNECTING:"Подключение…",
        SYNCING:"Синхронизация…", LIVE:"В сети", DISCONNECTED:"Нет связи · переподключение…",
        ERROR:"Ошибка хранилища", UNSUPPORTED:"Чаты на этой платформе пока недоступны"})[social.connection] || ""
    function action(op,args) { messaging.submit(op,args) }
    function contact(id) { return contacts.find(c => c.id === id) }
    function confirmAction(title,op,args) {
        confirmation.title = title
        confirmation.op = op
        confirmation.args = args
        confirmation.open()
    }
    function notify(message) { toast.text = message; toastTimer.restart() }
    function createGroup() { groupDialog.begin(null) }
    function manageGroup(group) { groupDialog.begin(group) }
    Connections {
        target: shell.messaging
        function onOpened(id) { shell.chat(id) }
        function onReset() {
            shell.peer = ""
            confirmation.close()
            groupDialog.close()
            phone.close()
            shell.callPeer = shell.owner
            toast.text = ""
        }
        function onCompleted(op,result,args) {
            if (result === "OK") {
                if (op === "invite" || op === "create") groupDialog.close()
                if (op === "invite") shell.notify("Приглашение отправлено")
                if (op === "request") shell.notify("Запрос отправлен")
                return
            }
            shell.notify(({SEND_REJECTED:"Сервер отклонил сообщение", PENDING:"Запрос отправлен", NOT_ALLOWED:"Действие недоступно. Проверьте статус контакта.",
                UNBLOCK_FIRST:"Сначала снимите блокировку", RATE_LIMITED:"Слишком много запросов. Попробуйте позже.",
                INVALID:"Проверьте введённые данные", NOT_FOUND:"Запись уже недоступна",
                OFFLINE:"Нет связи с сервером"})[result] || "Не удалось выполнить действие")
        }
    }
    property int profile: 0
    property var game: ({id:0, name:"", minutes:0})
    property var slides: []
    property var owner: ({name:steam.account, id:steam.account, color:"#675da3"})
    property var visitor: ({})
    property var viewing: owner
    property string lookupError: ""
    property bool looking: false
    function person(data) {
        return Object.assign({}, data, {color:"#675da3",subtitle:data.playing ||
            (["Не в сети","В сети","Занят","Отошёл","Спит","Хочет обменяться","Хочет играть"][data.state] || "Steam")})
    }
    function lookup(query, show = false) {
        showResult = show
        looking = true
        lookupError = ""
        steam.profile(query)
    }
    function publicProfile(user) {
        go(6)
        visitor = user
        profile = user.id === steam.account ? 0 : -1
    }
    function browse(user) {
        go(0)
        viewing = user
        library.showAccount(user.id)
    }
    Component.onCompleted: lookup(steam.account)
    Connections {
        target: shell.steam
        function onIdentityChanged() {
            shell.owner = {name:shell.steam.account,id:shell.steam.account,color:"#675da3"}
            shell.profile = 0
            shell.visitor = {}
            shell.queue = []
            shell.browse(shell.owner)
            shell.history = []
            shell.lookup(shell.steam.account)
        }
        function onProfileReady(data,error) {
            shell.looking = false
            shell.lookupError = error
            if (error) { shell.showResult = false; return }
            const info = shell.person(data)
            if (info.id === shell.steam.account) {
                shell.owner = info
                if (shell.viewing.id === info.id) shell.viewing = info
            }
            if (shell.showResult) shell.publicProfile(info)
            shell.showResult = false
        }
    }
    property bool showResult: false
    property var queue: []
    property var callPeer: owner
    function go(next) {
        if (next === page) return
        history = history.concat([{page,peer,profile,game,visitor,viewing}]).slice(-40)
        page = next
    }
    function back() {
        if (!history.length) return
        const last = history[history.length-1]
        history = history.slice(0,-1)
        peer = last.peer
        if (peer && last.page === 2) action("select",{id:peer})
        if (last.profile < 0) visitor = last.visitor
        profile = last.profile
        game = last.game
        if (viewing.id !== last.viewing.id) {
            viewing = last.viewing
            library.showAccount(viewing.id)
        }
        page = last.page
    }
    function openGame(g) {
        go(5)
        game = g
    }
    function chat(id) {
        go(2)
        peer = id
        action("select",{id:id})
    }
    function showProfile(i) { go(6); profile = i }
    function call(i, incoming = false) {
        callPeer = i
        phone.incoming = incoming
        phone.open()
    }
    Shortcut { sequence: "Alt+Left"; onActivated: chats.selecting ? chats.clearSelection() : shell.back() }
    Shortcut { sequence: "Escape"; enabled: !phone.opened && !gallery.opened && !confirmation.opened && !groupDialog.opened; onActivated: chats.selecting ? chats.clearSelection() : shell.back() }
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
                Label { visible: shell.width > 1040; text: (shell.steam.signedIn ? "" : "Гость · ") + shell.owner.name; textFormat: Text.PlainText; Layout.maximumWidth: 130; elide: Text.ElideRight; font.weight: Font.Medium }
                Portrait {
                    person: shell.owner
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
            ChatPage { id: chats; hub: shell }
            FriendsPage { hub: shell }
            SettingsPage { hub: shell }
            StorePage { hub: shell; onPreview: index => { gallery.current = index; gallery.open() } }
            ProfilePage { hub: shell }
        }
    }
    Dialog {
        id: confirmation
        property string op
        property var args
        anchors.centerIn: parent
        modal: true
        standardButtons: Dialog.Yes | Dialog.Cancel
        onAccepted: shell.action(op,args)
    }
    GroupDialog { id: groupDialog; hub: shell }
    Label {
        id: toast
        parent: Overlay.overlay
        z: 100
        anchors.horizontalCenter: parent.horizontalCenter
        anchors.bottom: parent.bottom
        anchors.bottomMargin: 32
        visible: text.length > 0
        padding: 16
        background: Rectangle { radius: 12; color: "#554683" }
        Timer { id: toastTimer; interval: 3500; onTriggered: toast.text = "" }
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
            Portrait { person: shell.callPeer || shell.owner; Layout.alignment: Qt.AlignHCenter; implicitWidth: 86; implicitHeight: 86 }
            Label { text: shell.callPeer ? shell.callPeer.name : ""; textFormat: Text.PlainText; font.pixelSize: 24; Layout.alignment: Qt.AlignHCenter }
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
        id: gallery
        width: shell.width
        height: shell.height
        modal: true
        property int current: 0
        readonly property var slides: shell.slides
        background: Rectangle { color: "#090a10" }
        Image { anchors.fill: parent; anchors.margins: 56; source: gallery.opened ? (gallery.slides[gallery.current] || "") : ""; fillMode: Image.PreserveAspectFit }
        ActionChip { anchors.right: parent.right; text: "Закрыть"; onClicked: gallery.close() }
        ActionChip { anchors.verticalCenter: parent.verticalCenter; text: "←"; onClicked: gallery.current = (gallery.current + gallery.slides.length - 1) % gallery.slides.length }
        ActionChip { anchors.right: parent.right; anchors.verticalCenter: parent.verticalCenter; text: "→"; onClicked: gallery.current = (gallery.current + 1) % gallery.slides.length }
    }
}
