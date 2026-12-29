import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import "Mock.js" as Mock

ColumnLayout {
    id: friends
    required property var hub
    property int tab: 0
    spacing: 14
    Label { text: "Друзья"; font.pixelSize: 30; font.bold: true; Layout.leftMargin: 32; Layout.topMargin: 26 }
    RowLayout {
        Layout.leftMargin: 32
        spacing: 8
        Repeater {
            model: ["Друзья Steam","Контакты","Запросы · " + hub.pending.length,"Группы","Поиск"]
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
        placeholderText: friends.tab === 4 ? "Имя или Steam ID" : "Найти по имени"
    }
    ListView {
        id: people
        Layout.fillWidth: true
        Layout.fillHeight: true
        Layout.leftMargin: 32
        Layout.rightMargin: 32
        clip: true
        spacing: 8
        model: [[1,2,6],hub.contacts,hub.pending,[4],[1,2,3,5,6]][friends.tab].filter(i =>
            Mock.people[i].name.toLowerCase().includes(query.text.trim().toLowerCase()) || ("7656119800000000"+i).includes(query.text.trim()))
        Label { anchors.centerIn: parent; visible: !people.count; text: friends.tab === 2 ? "Нет новых запросов" : "Никого не нашли"; color: "#aab1c4" }
        delegate: RowLayout {
            required property int modelData
            id: item
            width: people.width
            spacing: 10
            PeopleRow { Layout.fillWidth: true; who: item.modelData; onChosen: hub.showProfile(who) }
            ActionChip {
                visible: friends.tab === 2
                text: "Отклонить"
                danger: true
                onClicked: hub.pending = hub.pending.filter(i => i !== item.modelData)
            }
            ActionChip {
                property bool add: item.modelData !== 4 && !hub.contacts.includes(item.modelData)
                text: add ? (friends.tab === 2 ? "Принять" : "Добавить") : "Написать"
                primary: true
                onClicked: {
                    const id = item.modelData
                    if (!add) { hub.chat(id); return }
                    hub.contacts = hub.contacts.concat([id])
                    hub.pending = hub.pending.filter(i => i !== id)
                }
            }
        }
    }
}
