import QtQuick
import QtQuick.Controls.Basic
import QtQuick.Layouts

Rectangle {
    id: tile
    required property var person
    property string detail: person.subtitle || ""
    property bool active: false
    signal chosen()
    implicitHeight: 72
    radius: 13
    color: active ? "#35314c" : hover.hovered ? "#292d37" : "#1d2028"
    HoverHandler { id: hover; cursorShape: Qt.PointingHandCursor }
    TapHandler { onTapped: tile.chosen() }
    RowLayout {
        anchors.fill: parent
        anchors.margins: 14
        spacing: 14
        Portrait { person: tile.person }
        ColumnLayout {
            Layout.fillWidth: true
            spacing: 5
            Label { text: tile.person.name; textFormat: Text.PlainText; Layout.fillWidth: true; elide: Text.ElideRight; font.pixelSize: 16; font.weight: Font.DemiBold }
            Label { text: tile.detail; textFormat: Text.PlainText; Layout.fillWidth: true; elide: Text.ElideRight; color: "#a6adbf" }
        }
    }
}
