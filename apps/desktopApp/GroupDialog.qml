import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

Popup {
    id: dialog
    required property var hub
    property string groupId: ""
    readonly property var group: hub.groups.find(g => g.id === groupId)
    readonly property var members: group ? group.members : []
    property var selected: []
    property bool busy: false
    modal: true
    anchors.centerIn: parent
    width: 490
    height: Math.min(580,hub.height-60)
    padding: 24
    background: Rectangle { radius: 18; color: "#1d2028" }
    function begin(item) {
        groupId = item ? item.id : ""
        selected = []
        name.clear()
        open()
    }
    Connections {
        target: dialog.hub.messaging
        function onCompleted(op,result,args) {
            if (op === "create" || op === "invite") dialog.busy = false
        }
        function onReset() { dialog.busy = false }
    }
    ColumnLayout {
        anchors.fill: parent
        spacing: 12
        RowLayout {
            Label { Layout.fillWidth: true; textFormat: Text.PlainText; text: dialog.group ? dialog.group.name : "Новая группа"; font.pixelSize: 21; elide: Text.ElideRight }
            ActionChip { text: "Закрыть"; onClicked: dialog.close() }
        }
        TextField { id: name; visible: !dialog.groupId; placeholderText: "Название группы"; Layout.fillWidth: true }
        Label { visible: !!dialog.group; text: "Участники · " + dialog.members.length; color: "#bcb4ef" }
        ListView {
            visible: !!dialog.group
            Layout.fillWidth: true
            Layout.preferredHeight: 110
            clip: true
            model: dialog.members
            delegate: Label {
                required property var modelData
                text: modelData.name
                textFormat: Text.PlainText
                padding: 6
            }
            ScrollBar.vertical: ScrollBar {}
        }
        Label { text: "Пригласить из контактов"; color: "#bcb4ef" }
        ListView {
            id: candidates
            Layout.fillWidth: true
            Layout.fillHeight: true
            clip: true
            model: hub.contacts.filter(c => c.level !== "imposter" && !dialog.members.some(m => m.id === c.id))
            Label { visible: !candidates.count; text: "Нет доступных контактов"; color: "#a5a6be" }
            delegate: CheckDelegate {
                required property var modelData
                width: candidates.width
                contentItem: Label { text: modelData.name; textFormat: Text.PlainText; elide: Text.ElideRight; rightPadding: 40 }
                checked: dialog.selected.includes(modelData.id)
                onClicked: {
                    const without = dialog.selected.filter(i => i !== modelData.id)
                    dialog.selected = checked ? (dialog.groupId ? [modelData.id] : without.concat([modelData.id])) : without
                }
            }
            ScrollBar.vertical: ScrollBar {}
        }
        ActionChip {
            primary: true
            text: dialog.groupId ? "Отправить приглашение" : "Создать группу"
            enabled: !dialog.busy && (dialog.groupId ? !!dialog.group && dialog.selected.length === 1 : name.text.trim().length > 0)
            onClicked: {
                dialog.busy = true
                if (dialog.groupId) hub.action("invite",{id:dialog.groupId,user:dialog.selected[0]})
                else hub.action("create",{name:name.text.trim(),members:dialog.selected})
            }
        }
    }
}
