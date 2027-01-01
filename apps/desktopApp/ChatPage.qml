import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

Item {
    id: chat
    required property var hub
    readonly property var current: hub.threads.find(t => t.id === hub.peer) || null
    readonly property var history: hub.social.history && hub.social.history.id === hub.peer ? hub.social.history : null
    property var drafts: ({})
    property bool sending: false
    property bool loadingOlder: false
    property var selectedIds: []
    readonly property bool selecting: selectedIds.length > 0
    readonly property var selectedRows: selecting && history
        ? history.rows.filter(row => selectedIds.includes(row.id)) : []
    readonly property var deletable: selectedRows.filter(row => row.mine)

    function clearSelection() { selectedIds = [] }
    function sideAction(id) {
        if (selecting) clearSelection()
        else selectedIds = [id]
    }
    function toggleSelection(id) {
        if (selectedIds.includes(id)) selectedIds = selectedIds.filter(value => value !== id)
        else if (selectedIds.length < 100) selectedIds = selectedIds.concat(id)
        else hub.notify("Можно выбрать до 100 сообщений")
    }
    function copySelection() {
        hub.messaging.copyText(selectedRows.map(row =>
            "[" + row.sender + " : " + row.time + "] :\n[" + row.text + "]").join("\n\n"))
        clearSelection()
        hub.notify("Скопировано")
    }
    function deleteSelection() {
        const rows = deletable
        clearSelection()
        for (const row of rows) hub.action("deleteMessage", {id: row.id})
    }
    onHistoryChanged: {
        if (selecting) {
            const rows = history ? history.rows : []
            selectedIds = selectedIds.filter(id => rows.some(row => row.id === id))
        }
    }
    onVisibleChanged: if (!visible) clearSelection()

    function send() {
        if (!current || !current.writable || sending || !input.text.trim()) return
        sending = true
        hub.action("send",{id:current.id,text:input.text})
    }
    Connections {
        target: hub.messaging
        function onReset() {
            chat.clearSelection()
            chat.drafts = {}
            chat.sending = false
            chat.loadingOlder = false
            input.clear()
            filter.clear()
        }
        function onCompleted(op,result,args) {
            if (op === "older") chat.loadingOlder = false
            if (op !== "send") return
            chat.sending = false
            if (result === "OK" && chat.drafts[args.id] === args.text) {
                chat.drafts[args.id] = ""
                if (hub.peer === args.id) input.clear()
            }
        }
    }
    Connections {
        target: hub
        function onPeerChanged() {
            chat.clearSelection()
            input.text = chat.drafts[hub.peer] || ""
            feed.follow = true
        }
    }
    RowLayout {
        anchors.fill: parent
        anchors.margins: 24
        spacing: 18
        ColumnLayout {
            Layout.preferredWidth: Math.min(320,chat.width*0.32)
            Layout.maximumWidth: Layout.preferredWidth
            Layout.fillHeight: true
            spacing: 12
            RowLayout {
                Label { text: "Чаты"; font.pixelSize: 28; font.bold: true; Layout.fillWidth: true }
                ActionChip { text: "+ Группа"; enabled: hub.steam.signedIn; onClicked: hub.createGroup() }
            }
            Label { text: hub.connection; color: hub.social.connection === "LIVE" ? "#94e0c4" : "#bfb9e2"; wrapMode: Text.Wrap; Layout.fillWidth: true }
            TextField { id: filter; Layout.fillWidth: true; placeholderText: "Поиск по чатам"; implicitHeight: 38 }
            ListView {
                Layout.fillWidth: true
                Layout.fillHeight: true
                clip: true
                spacing: 6
                model: hub.threads.filter(t => t.name.toLowerCase().includes(filter.text.toLowerCase()))
                delegate: PeopleRow {
                    required property var modelData
                    width: ListView.view.width
                    person: modelData
                    active: person.id === hub.peer
                    detail: person.last || (person.group ? "Группа" : "Личный чат")
                    onChosen: hub.chat(person.id)
                }
                ScrollBar.vertical: ScrollBar {}
            }
        }
        Rectangle {
            Layout.fillHeight: true
            Layout.fillWidth: true
            radius: 18
            color: "#1a1d25"
            ColumnLayout {
                anchors.centerIn: parent
                visible: !chat.current
                spacing: 14
                Label { text: hub.steam.signedIn ? (hub.threads.length ? "Выберите чат" : "Начните переписку с контактом") : "Войдите в Picasso для общения"; font.pixelSize: 17 }
                ActionChip {
                    Layout.alignment: Qt.AlignHCenter
                    primary: true
                    text: hub.steam.signedIn ? "Открыть друзей" : "Вход через Steam"
                    onClicked: hub.steam.signedIn ? hub.go(3) : hub.showProfile(0)
                }
            }
            ColumnLayout {
                visible: !!chat.current
                anchors.fill: parent
                anchors.margins: 16
                spacing: 12
                RowLayout {
                    visible: chat.selecting
                    Layout.preferredHeight: 72
                    Layout.fillWidth: true
                    ActionChip {
                        text: "✕"
                        Accessible.name: "Отменить выделение"
                        onClicked: chat.clearSelection()
                    }
                    Label {
                        Layout.fillWidth: true
                        text: "Выбрано: " + chat.selectedIds.length
                        color: "#c6bcff"
                        font.bold: true
                    }
                    ActionChip { text: "Копировать"; active: true; onClicked: chat.copySelection() }
                    ActionChip {
                        text: "Удалить (" + chat.deletable.length + ")"
                        danger: true
                        enabled: chat.deletable.length > 0
                        ToolTip.visible: hovered && chat.deletable.length !== chat.selectedIds.length
                        ToolTip.text: "Можно удалить только свои сообщения"
                        onClicked: chat.deleteSelection()
                    }
                }
                RowLayout {
                    visible: !chat.selecting
                    PeopleRow {
                        Layout.fillWidth: true
                        person: chat.current || {name:""}
                        detail: person.group ? "Участников: " + person.members.length : "Личный чат"
                        onChosen: {
                            if (person.group) hub.manageGroup(person)
                            else hub.publicProfile({id:person.peer,name:person.name,avatar:person.avatar})
                        }
                    }
                    ActionChip {
                        text: chat.current && chat.current.group ? "Участники" : "•••"
                        onClicked: chat.current && chat.current.group ? hub.manageGroup(chat.current) : actions.open()
                        Menu {
                            id: actions
                            MenuItem { text: "Звонок · демо"; onTriggered: hub.call(chat.current) }
                            MenuItem { text: "Входящий звонок · демо"; onTriggered: hub.call(chat.current,true) }
                            MenuItem { text: "Удалить чат"; onTriggered: hub.confirmAction("Удалить чат для обоих участников?","deleteDm",{id:hub.peer}) }
                        }
                    }
                }
                ActionChip {
                    Layout.alignment: Qt.AlignHCenter
                    visible: !!chat.history && chat.history.more
                    text: "Загрузить предыдущие"
                    enabled: !chat.loadingOlder
                    onClicked: {
                        feed.follow = false
                        chat.loadingOlder = true
                        hub.action("older",{id:hub.peer})
                    }
                }
                ListView {
                    id: feed
                    property bool follow: true
                    Layout.fillWidth: true
                    Layout.fillHeight: true
                    clip: true
                    spacing: 10
                    model: chat.history ? chat.history.rows : []
                    onMovementEnded: follow = atYEnd
                    onModelChanged: if (follow) Qt.callLater(positionViewAtEnd)
                    ScrollBar.vertical: ScrollBar {}
                    delegate: Item {
                        id: line
                        required property var modelData
                        readonly property bool selected: chat.selectedIds.includes(modelData.id)
                        width: feed.width - 10
                        height: bubble.height
                        Rectangle {
                            anchors.fill: parent
                            radius: 14
                            color: line.selected ? "#302c47" : "transparent"
                        }
                        Rectangle {
                            visible: chat.selecting
                            width: 22
                            height: width
                            radius: width / 2
                            x: 6
                            anchors.verticalCenter: parent.verticalCenter
                            color: line.selected ? "#b6a6ff" : "transparent"
                            border.color: line.selected ? "#b6a6ff" : "#918bad"
                            Label { anchors.centerIn: parent; visible: line.selected; text: "✓"; color: "#17152c" }
                        }
                        Rectangle {
                            id: bubble
                            x: line.modelData.mine ? line.width - width : (chat.selecting ? 38 : 0)
                            width: Math.min(feed.width * 0.83,Math.max(182,body.implicitWidth+32))
                            height: contents.implicitHeight + 20
                            color: line.modelData.mine ? "#524587" : "#2b303d"
                            radius: 14
                            Column {
                                id: contents
                                width: parent.width - 26
                                anchors.centerIn: parent
                                spacing: 5
                                Label { visible: !line.modelData.mine; width: parent.width; elide: Text.ElideRight; textFormat: Text.PlainText; text: line.modelData.sender; color: "#c5b9ff" }
                                Label { id: body; width: parent.width; text: line.modelData.text; textFormat: Text.PlainText; wrapMode: Text.Wrap; font.pixelSize: 15 }
                                Label {
                                    text: Qt.formatDateTime(new Date(line.modelData.time),"dd.MM hh:mm") +
                                        (line.modelData.mine ? ({PENDING:"  ·  …",SENT:"  ✓",FAILED:"  ·  Ошибка"})[line.modelData.status] : "")
                                    color: "#cdcde0"; font.pixelSize: 11
                                }
                                ToolButton {
                                    enabled: !chat.selecting
                                    visible: line.modelData.mine && line.modelData.status === "FAILED"
                                    text: "Повторить"
                                    onClicked: hub.action("retry",{id:line.modelData.id})
                                }
                            }
                        }
                        TapHandler {
                            acceptedButtons: Qt.RightButton
                            onTapped: chat.sideAction(line.modelData.id)
                        }
                        TapHandler {
                            acceptedButtons: Qt.LeftButton
                            onLongPressed: chat.sideAction(line.modelData.id)
                            onTapped: if (chat.selecting) chat.toggleSelection(line.modelData.id)
                        }
                    }
                }
                RowLayout {
                    enabled: !!chat.current && chat.current.writable
                    TextField {
                        id: input
                        Layout.fillWidth: true
                        implicitHeight: 44
                        placeholderText: enabled ? "Сообщение" : "Только чтение"
                        onTextEdited: chat.drafts[hub.peer] = text
                        onAccepted: chat.send()
                    }
                    ActionChip { text: "Отправить"; primary: true; enabled: !chat.sending && input.text.trim().length > 0; onClicked: chat.send() }
                }
            }
        }
    }
}
