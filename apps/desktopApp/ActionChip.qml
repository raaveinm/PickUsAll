import QtQuick
import QtQuick.Controls.Basic

Button {
    id: chip
    property bool active: false
    property bool primary: false
    property bool danger: false
    leftPadding: 15
    rightPadding: 15
    implicitHeight: 38
    opacity: enabled ? 1 : 0.48
    hoverEnabled: true
    HoverHandler { cursorShape: Qt.PointingHandCursor }
    contentItem: Text {
        text: chip.text
        textFormat: Text.PlainText
        font.pixelSize: 14
        font.weight: Font.Medium
        color: chip.primary ? "#17152c" : chip.danger ? "#ffaaaa" : chip.active ? "#c6bcff" : "#e0e1ec"
        horizontalAlignment: Text.AlignHCenter
        verticalAlignment: Text.AlignVCenter
        elide: Text.ElideRight
    }
    background: Rectangle {
        radius: 10
        color: chip.primary ? (chip.hovered ? "#d2caff" : "#b6a6ff") :
               chip.active ? "#393350" : chip.hovered ? "#343945" : "#242832"
        border.color: chip.visualFocus ? "#c6bcff" : "transparent"
    }
}
