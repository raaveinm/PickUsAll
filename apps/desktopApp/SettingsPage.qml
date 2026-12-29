import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

Item {
    id: settings
    property int section: 0
    property var servers: ["Picasso EU","Picasso Local"]
    property int selectedServer: 0
    property var sections: ["Серверы","Приложение","Оформление","Поведение"]
    component Option: RowLayout {
        required property string caption
        Layout.fillWidth: true
        Label { text: parent.caption; Layout.fillWidth: true; font.pixelSize: 15; wrapMode: Text.Wrap }
    }
    RowLayout {
        anchors.fill: parent
        anchors.margins: 30
        spacing: 28
        ColumnLayout {
            Layout.alignment: Qt.AlignTop
            spacing: 10
            Label { text: "Настройки"; font.pixelSize: 28; font.bold: true; Layout.bottomMargin: 12 }
            Repeater {
                model: settings.sections
                ActionChip {
                    required property int index
                    required property string modelData
                    Layout.preferredWidth: 196
                    text: modelData
                    active: settings.section === index
                    onClicked: settings.section = index
                }
            }
        }
        Rectangle {
            color: "#1c2029"
            radius: 18
            Layout.fillWidth: true
            Layout.fillHeight: true
            ColumnLayout {
                anchors.fill: parent
                anchors.margins: 24
                spacing: 18
                Label { text: settings.sections[settings.section]; font.pixelSize: 23; font.bold: true }
                Label { text: "Демо · Изменения действуют только в этом окне"; color: "#aaaec3" }
                StackLayout {
                    currentIndex: settings.section
                    Layout.fillHeight: true
                    Layout.fillWidth: true
                    ColumnLayout {
                        spacing: 12
                        RowLayout {
                            TextField { id: host; placeholderText: "Адрес сервера"; Layout.fillWidth: true }
                            ActionChip {
                                text: "Добавить"
                                primary: true
                                enabled: host.text.trim().length && !settings.servers.includes(host.text.trim())
                                onClicked: { settings.servers = settings.servers.concat([host.text.trim()]); host.clear() }
                            }
                        }
                        ListView {
                            id: serverList
                            Layout.fillHeight: true
                            Layout.fillWidth: true
                            model: settings.servers
                            clip: true
                            spacing: 8
                            delegate: RowLayout {
                                required property int index
                                required property string modelData
                                width: serverList.width
                                RadioButton {
                                    Layout.fillWidth: true
                                    text: modelData
                                    checked: index === settings.selectedServer
                                    onClicked: settings.selectedServer = index
                                }
                                Label { text: (16+index*11)+" мс"; color: "#85d8be" }
                                ActionChip {
                                    text: "Удалить"; danger: true; enabled: index !== settings.selectedServer
                                    onClicked: {
                                        const i = index
                                        if (i < settings.selectedServer) settings.selectedServer--
                                        settings.servers = settings.servers.filter((_,j) => i !== j)
                                    }
                                }
                            }
                        }
                    }
                    ColumnLayout {
                        Option { caption: "Уведомления о сообщениях"; Switch { checked: true } }
                        Option { caption: "Показывать текст сообщения"; Switch {} }
                        Item { Layout.fillHeight: true }
                    }
                    ColumnLayout {
                        Option { caption: "Тема"; ComboBox { model: ["Тёмная","Светлая","Системная"] } }
                        Option { caption: "Динамические цвета"; Switch { checked: true } }
                        Option { caption: "Фон профиля Steam"; Switch { checked: true } }
                        Item { Layout.fillHeight: true }
                    }
                    ColumnLayout {
                        Option { caption: "При закрытии"; ComboBox { model: ["Выйти","Свернуть в трей"] } }
                        Option { caption: "Скрывать значок в трее"; Switch {} }
                        Label { text: "Сочетания клавиш"; font.pixelSize: 18; font.bold: true; Layout.topMargin: 18 }
                        Option { caption: "Назад"; Label { text: "Alt + ←" } }
                        Option { caption: "Закрыть просмотр"; Label { text: "Esc" } }
                        Item { Layout.fillHeight: true }
                    }
                }
            }
        }
    }
}
