import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts
import "Mock.js" as Mock

Item {
    id: chat
    required property var hub
    readonly property var person: Mock.people[hub.peer]
    readonly property var messages: hub.threads[hub.peer] || []
    property var drafts: ({})
    function send() {
        const value = input.text.trim()
        if (!value) return
        const copy = Object.assign({},hub.threads)
        copy[hub.peer] = messages.concat([{mine:true,body:value}])
        hub.threads = copy
        input.clear()
        input.forceActiveFocus()
    }
    RowLayout {
        anchors.fill: parent
        anchors.margins: 24
        spacing: 18
        ColumnLayout {
            Layout.preferredWidth: Math.min(320,chat.width * 0.32)
            Layout.maximumWidth: Layout.preferredWidth
            Layout.fillHeight: true
            spacing: 12
            Label { text: "Чаты"; font.pixelSize: 28; font.bold: true }
            ActionChip {
                text: "Демо входящего звонка"
                onClicked: hub.call(chat.person.group ? 1 : hub.peer,true)
            }
            TextField { id: filter; Layout.fillWidth: true; placeholderText: "Поиск по чатам"; implicitHeight: 38 }
            ListView {
                Layout.fillWidth: true
                Layout.fillHeight: true
                clip: true
                spacing: 6
                model: [1,4,2,3,5,6].filter(i => (i < 5 || hub.threads[i] || i === hub.peer || hub.contacts.includes(i)) && Mock.people[i].name.toLowerCase().includes(filter.text.toLowerCase()))
                delegate: PeopleRow {
                    required property int modelData
                    width: ListView.view.width
                    who: modelData
                    active: who === hub.peer
                    detail: {
                        const list = hub.threads[who] || []
                        const last = list[list.length-1]
                        return last ? last.body || last : person.subtitle
                    }
                    onChosen: hub.peer = who
                }
            }
        }
        Rectangle {
            Layout.fillHeight: true
            Layout.fillWidth: true
            radius: 18
            color: "#1a1d25"
            ColumnLayout {
                anchors.fill: parent
                anchors.margins: 16
                spacing: 14
                RowLayout {
                    PeopleRow { Layout.fillWidth: true; who: hub.peer; onChosen: hub.showProfile(hub.peer) }
                    ActionChip { text: chat.person.group ? "Участники" : "Позвонить"; onClicked: chat.person.group ? hub.showProfile(4) : hub.call(hub.peer) }
                }
                Label { Layout.alignment: Qt.AlignHCenter; text: "Сегодня  ·  Демо"; color: "#a8aabd" }
                ListView {
                    id: feed
                    Layout.fillWidth: true
                    Layout.fillHeight: true
                    clip: true
                    spacing: 10
                    model: chat.messages
                    onModelChanged: Qt.callLater(positionViewAtEnd)
                    delegate: Item {
                        required property var modelData
                        required property int index
                        readonly property bool mine: typeof modelData === "string" ? index === 1 : modelData.mine
                        width: feed.width
                        height: bubble.height
                        Rectangle {
                            id: bubble
                            x: parent.mine ? parent.width - width : 0
                            width: Math.min(feed.width * 0.8, body.implicitWidth + 36)
                            height: body.contentHeight + 26
                            color: parent.mine ? "#524587" : "#2b303d"
                            radius: 16
                            Label {
                                id: body
                                width: parent.width - 32
                                anchors.centerIn: parent
                                text: modelData.body || modelData
                                textFormat: Text.PlainText
                                wrapMode: Text.Wrap
                                font.pixelSize: 15
                            }
                        }
                    }
                }
                RowLayout {
                    TextField {
                        id: input
                        Layout.fillWidth: true
                        implicitHeight: 44
                        placeholderText: "Сообщение"
                        text: chat.drafts[hub.peer] || ""
                        onTextChanged: chat.drafts[hub.peer] = text
                        onAccepted: chat.send()
                    }
                    ActionChip { text: "Отправить"; primary: true; enabled: input.text.trim().length > 0; onClicked: chat.send() }
                }
            }
        }
    }
}
