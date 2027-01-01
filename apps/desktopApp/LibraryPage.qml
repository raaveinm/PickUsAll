import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

Item {
    required property var hub
    readonly property var library: hub.library
    readonly property int gutter: width < 700 ? 16 : 32
    ColumnLayout {
        anchors.fill: parent
        anchors.leftMargin: gutter
        anchors.rightMargin: gutter
        anchors.topMargin: 24
        spacing: 16
        RowLayout {
            spacing: 12
            Label { text: "Библиотека"; font.pixelSize: hub.width < 700 ? 24 : 32; font.bold: true }
            Label {
                visible: library.total > 0
                text: search.text.length ? grid.count + " / " + library.total : library.total
                font.pixelSize: 16
                color: "#b4b8ff"
            }
            Item { Layout.fillWidth: true }
            ActionChip {
                text: hub.viewing.name
                Layout.maximumWidth: 190
                onClicked: hub.publicProfile(hub.viewing)
            }
            ActionChip {
                visible: hub.viewing.id !== hub.steam.account
                text: "Назад к " + hub.owner.name
                Layout.maximumWidth: 165
                onClicked: hub.browse(hub.owner)
            }
            ActionChip {
                visible: !hub.steam.signedIn && hub.viewing.id === hub.steam.account
                text: hub.steam.waiting ? "Ожидание входа" : "Войти через Steam"
                primary: true
                onClicked: {
                    hub.showProfile(0)
                    if (!hub.steam.waiting) hub.steam.login()
                }
            }
            Button {
                text: "↻"
                font.pixelSize: 24
                enabled: !library.loading
                Accessible.name: "Обновить библиотеку"
                ToolTip.visible: hovered
                ToolTip.text: Accessible.name
                onClicked: library.refresh()
                background: Rectangle { radius: 10; color: parent.hovered ? "#383e50" : "#242832" }
            }
        }
        RowLayout {
            spacing: 12
            TextField {
                id: search
                Layout.fillWidth: true
                Layout.preferredHeight: 42
                leftPadding: 15
                rightPadding: 34
                placeholderText: "Поиск игр"
                font.pixelSize: 15
                onTextChanged: {
                    library.search(text)
                    grid.positionViewAtBeginning()
                }
                background: Rectangle {
                    color: "#20232b"; radius: 10
                    border.color: search.activeFocus ? "#a7aaff" : "#323642"
                }
                ToolButton {
                    visible: search.text.length
                    anchors.right: parent.right
                    anchors.verticalCenter: parent.verticalCenter
                    text: "×"
                    onClicked: search.clear()
                }
            }
            ComboBox {
                id: order
                Layout.preferredWidth: hub.width < 600 ? 165 : 220
                Layout.preferredHeight: 42
                font.pixelSize: 14
                model: ["По названию", "По времени игры", "Недавние игры"]
                background: Rectangle { radius: 10; color: order.hovered ? "#303542" : "#242832" }
                onActivated: index => {
                    library.orderBy(index)
                    grid.positionViewAtBeginning()
                }
            }
        }
        Label {
            visible: library.error.length > 0
            text: library.error
            color: "#ffb5ad"
            Layout.fillWidth: true
            wrapMode: Text.Wrap
        }
        Item {
            Layout.fillWidth: true
            Layout.fillHeight: true
            GridView {
                id: grid
                anchors.fill: parent
                anchors.margins: -7
                anchors.topMargin: 0
                anchors.bottomMargin: 0
                clip: true
                boundsBehavior: Flickable.StopAtBounds
                cellWidth: width / Math.max(1, Math.floor(width / (hub.width < 700 ? 110 : 220)))
                cellHeight: (cellWidth - 14) * 1.5 + 14
                model: library
                ScrollBar.vertical: ScrollBar {}
                delegate: Item {
                    required property int appId
                    required property string gameName
                    required property int minutes
                    required property string iconHash
                    TapHandler { onTapped: hub.openGame({id: appId, name: gameName, minutes: minutes}) }
                    HoverHandler { cursorShape: Qt.PointingHandCursor }
                    width: grid.cellWidth
                    height: grid.cellHeight
                    Rectangle {
                        anchors.fill: parent
                        anchors.margins: 7
                        color: "#252934"
                        radius: 12
                        clip: true
                        Image {
                            anchors.centerIn: parent
                            width: 42; height: 42
                            source: banner.status === Image.Error && iconHash
                                ? "https://media.steampowered.com/steamcommunity/public/images/apps/" + appId + "/" + iconHash + ".jpg" : ""
                        }
                        Image {
                            id: banner
                            anchors.centerIn: parent
                            width: parent.width
                            height: width * 215 / 460
                            fillMode: Image.PreserveAspectFit
                            source: cover.status === Image.Error
                                ? "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/" + appId + "/header.jpg" : ""
                        }
                        Image {
                            id: cover
                            anchors.fill: parent
                            source: "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/" + appId + "/library_600x900.jpg"
                            fillMode: Image.PreserveAspectCrop
                            asynchronous: true
                            sourceSize.width: 450
                            opacity: status === Image.Ready ? 1 : 0
                            Behavior on opacity { NumberAnimation { duration: 160 } }
                        }
                        Rectangle {
                            anchors.fill: parent
                            gradient: Gradient {
                                GradientStop { position: 0.55; color: "transparent" }
                                GradientStop { position: 1; color: "#f5080a10" }
                            }
                        }
                        Column {
                            anchors.bottom: parent.bottom
                            anchors.left: parent.left
                            anchors.right: parent.right
                            anchors.margins: 12
                            spacing: 4
                            Label {
                                width: parent.width
                                text: gameName
                                textFormat: Text.PlainText
                                font.pixelSize: hub.width < 700 ? 12 : 15
                                font.weight: Font.DemiBold
                                wrapMode: Text.Wrap
                                maximumLineCount: 2
                                elide: Text.ElideRight
                            }
                            Label {
                                text: minutes === 0 ? "Не запускалась" : minutes < 60 ? minutes + " мин" :
                                      (minutes / 60).toLocaleString(Qt.locale("ru_RU"), "f", 1) + " ч"
                                color: "#c2c8da"
                                font.pixelSize: 12
                            }
                        }
                        Rectangle {
                            anchors.fill: parent
                            anchors.margins: -6
                            radius: 17
                            color: "transparent"
                            border.width: 6
                            border.color: hub.color
                        }
                    }
                }
            }
            BusyIndicator { anchors.centerIn: parent; running: library.loading && !library.total }
            Label {
                anchors.centerIn: parent
                visible: !library.loading && !library.error && grid.count === 0
                text: library.total ? "Игры не найдены" : "Библиотека пуста"
                color: "#b5bbcc"
            }
        }
    }
}
