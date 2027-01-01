import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

ColumnLayout {
    id: bar
    required property var steam
    spacing: 10
    Label { text: "Сервер Picasso"; color: "#b3b9cc" }
    RowLayout {
        TextField {
            id: host
            Layout.fillWidth: true
            placeholderText: "https://pickusall.raaveinm.space"
            text: bar.steam.server
            enabled: !bar.steam.waiting
            selectByMouse: true
            onAccepted: bar.steam.selectServer(text)
            Connections {
                target: bar.steam
                function onIdentityChanged() { host.text = bar.steam.server }
            }
        }
        ActionChip {
            visible: host.text.trim() !== bar.steam.server && !bar.steam.waiting
            text: "Выбрать"
            onClicked: if (bar.steam.selectServer(host.text)) host.text = bar.steam.server
        }
        ActionChip {
            visible: host.text.trim() === bar.steam.server || bar.steam.waiting
            primary: !bar.steam.signedIn && !bar.steam.waiting
            text: bar.steam.waiting ? "Отменить" : bar.steam.signedIn ? "Выйти" : "Войти через Steam ↗"
            onClicked: {
                if (bar.steam.waiting) bar.steam.cancel()
                else if (bar.steam.signedIn) bar.steam.logout()
                else bar.steam.login()
            }
        }
    }
    Label { Layout.fillWidth: true; wrapMode: Text.Wrap; text: bar.steam.status; color: "#c4baff" }
}
