import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

ColumnLayout {
    id: friends
    required property var hub
    property int tab: 0
    property var steamFriends: []
    property bool requested: false
    property bool loading: false
    property string failure: ""
    function refresh() {
        loading = true
        requested = true
        failure = ""
        hub.steam.friends()
    }
    function searchProfile() {
        if (query.text.trim() && !hub.looking) hub.lookup(query.text.trim(),true)
    }
    onVisibleChanged: if (visible && hub && !requested) refresh()
    Connections {
        target: friends.hub.steam
        function onIdentityChanged() {
            friends.requested = false
            friends.steamFriends = []
            if (friends.visible) friends.refresh()
        }
        function onFriendsReady(people,error) {
            friends.loading = false
            friends.failure = error
            friends.steamFriends = people.map(p => friends.hub.person(p))
        }
    }
    spacing: 14
    Label { text: "Друзья"; font.pixelSize: 30; font.bold: true; Layout.leftMargin: 32; Layout.topMargin: 26 }
    RowLayout {
        Layout.leftMargin: 32
        spacing: 8
        Repeater {
            model: ["Друзья Steam","Контакты","Запросы · " + (hub.pending.length + hub.invites.length),"Группы","Поиск Steam"]
            ActionChip {
                required property int index
                required property string modelData
                text: modelData
                active: friends.tab === index
                onClicked: { friends.tab = index; query.clear() }
            }
        }
    }
    TextField {
        id: query
        Layout.fillWidth: true
        Layout.leftMargin: 32
        Layout.rightMargin: 32
        implicitHeight: 42
        placeholderText: friends.tab === 4 ? "Steam ID, ссылка на профиль или короткое имя Steam" : "Найти по имени"
        onAccepted: if (friends.tab === 4) friends.searchProfile()
    }
    RowLayout {
        Layout.leftMargin: 32
        visible: friends.tab === 4
        ActionChip { primary: true; enabled: !hub.looking && query.text.trim().length > 0; text: "Найти в Steam"; onClicked: friends.searchProfile() }
        Label { text: hub.looking ? "Поиск…" : hub.lookupError }
    }
    RowLayout {
        visible: friends.tab === 0
        Layout.leftMargin: 32
        ActionChip { text: "Обновить"; enabled: !friends.loading; onClicked: friends.refresh() }
        Label { text: friends.loading ? "Загрузка…" : friends.failure || (friends.steamFriends.length ? "Друзей: " + friends.steamFriends.length : "Список пуст или закрыт") }
    }
    ListView {
        id: steamList
        visible: friends.tab === 0
        Layout.fillWidth: true
        Layout.fillHeight: true
        Layout.leftMargin: 32
        Layout.rightMargin: 32
        clip: true
        spacing: 8
        model: friends.steamFriends.filter(p => p.name.toLowerCase().includes(query.text.trim().toLowerCase()))
        delegate: PeopleRow {
            required property var modelData
            width: steamList.width
            person: modelData
            onChosen: hub.publicProfile(modelData)
        }
        ScrollBar.vertical: ScrollBar {}
    }
    Item { visible: friends.tab === 4; Layout.fillHeight: true }
    RowLayout {
        visible: friends.tab > 0 && friends.tab < 4
        Layout.leftMargin: 32
        Layout.rightMargin: 32
        Label { text: hub.connection; color: "#bab3df"; Layout.fillWidth: true }
        ActionChip { visible: !hub.steam.signedIn; text: "Вход через Steam"; onClicked: hub.showProfile(0) }
        ActionChip { visible: hub.steam.signedIn; text: "Обновить"; onClicked: hub.action("refresh",{}) }
        ActionChip { visible: hub.steam.signedIn && friends.tab === 3; text: "+ Группа"; primary: true; onClicked: hub.createGroup() }
    }
    ListView {
        id: people
        visible: friends.tab > 0 && friends.tab < 4
        Layout.fillWidth: true
        Layout.fillHeight: true
        Layout.leftMargin: 32
        Layout.rightMargin: 32
        clip: true
        spacing: 8
        ScrollBar.vertical: ScrollBar {}
        function tagged(rows,kind) { return rows.map(r => Object.assign({},r,{kind:kind})) }
        model: {
            const rows = friends.tab === 1 ? tagged(hub.contacts,"contact") :
                friends.tab === 2 ? tagged(hub.invites,"invite").concat(tagged(hub.pending,"incoming"),tagged(hub.social.outgoing || [],"outgoing")) :
                tagged(hub.groups,"group")
            return rows.filter(p => p.name.toLowerCase().includes(query.text.trim().toLowerCase()))
        }
        Label {
            anchors.centerIn: parent
            visible: !people.count && hub.steam.signedIn
            text: query.text ? "Нет совпадений" : ["","Нет контактов","Нет запросов и приглашений","Нет групп"][friends.tab] || ""
            color: "#aaaec0"
        }
        delegate: RowLayout {
            id: item
            required property var modelData
            readonly property string kind: modelData.kind
            readonly property bool blocked: modelData.level === "imposter"
            width: people.width - 10
            spacing: 8
            PeopleRow {
                Layout.fillWidth: true
                person: item.modelData
                detail: {
                    switch (item.kind) {
                    case "group": return "Участников: " + person.members.length
                    case "invite": return "Приглашение от " + person.sender
                    case "incoming": return "Входящий запрос"
                    case "outgoing": return "Запрос отправлен"
                    default: return item.blocked ? "Заблокирован" : person.level === "friend" ? "Друг" : "Союзник"
                    }
                }
                onChosen: {
                    if (item.kind === "group") hub.manageGroup(person)
                    else if (item.kind !== "invite") hub.publicProfile(person)
                }
            }
            ActionChip {
                visible: item.kind === "contact"
                text: "Управление"
                onClicked: menu.open()
                Menu {
                    id: menu
                    MenuItem { visible: !item.blocked; height: visible ? implicitHeight : 0; text: item.modelData.level === "friend" ? "Сделать союзником" : "Сделать другом"; onTriggered: hub.action("level",{id:item.modelData.id,level:item.modelData.level === "friend" ? "ally" : "friend"}) }
                    MenuItem { visible: !item.blocked; height: visible ? implicitHeight : 0; text: "Заблокировать"; onTriggered: hub.confirmAction("Заблокировать контакт?","level",{id:item.modelData.id,level:"imposter"}) }
                    MenuItem { text: item.blocked ? "Разблокировать" : "Удалить"; onTriggered: hub.confirmAction(text + " контакт?","remove",{id:item.modelData.id}) }
                }
            }
            ActionChip {
                visible: friends.tab === 2
                text: item.kind === "outgoing" ? "Отозвать" : "Отклонить"
                danger: true
                onClicked: hub.action(item.kind === "invite" ? "dismiss" : "decline",{id:item.modelData.id})
            }
            ActionChip {
                visible: item.kind !== "outgoing" && !item.blocked
                text: friends.tab === 2 ? "Принять" : "Написать"
                primary: true
                onClicked: {
                    if (item.kind === "group") hub.chat(item.modelData.id)
                    else hub.action(({invite:"join",incoming:"accept",contact:"dm"})[item.kind],{id:item.modelData.id})
                }
            }
        }
    }
}
