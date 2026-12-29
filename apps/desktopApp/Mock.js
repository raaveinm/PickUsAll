const games = [
    {id:1808500, name:"ARC Raiders", minutes:16877, studio:"Embark Studios", genre:"Экшен · Кооператив", about:"Соберите снаряжение, поднимитесь на поверхность и вернитесь в Сперанцу. На пути к добыче вас ждут машины ARC и другие рейдеры."},
    {id:1091500, name:"Cyberpunk 2077", minutes:24634, studio:"CD PROJEKT RED", genre:"Ролевая игра · Открытый мир", about:"Исследуйте Найт-Сити в роли наёмника Ви. Создайте свой стиль боя, заводите союзников и решайте, кому доверить свою судьбу."},
    {id:2073850, name:"THE FINALS", minutes:4674, studio:"Embark Studios", genre:"Шутер · Командная игра", about:"Сражайтесь за победу на виртуальных аренах, где можно разрушать здания и менять ход матча вместе с командой."}
]
const people = [
    {name:"raaveinm", subtitle:"В сети", color:"#7264c8", hash:"b606d0c9249cbeb8ed8ce1c57c0fd0f3c9058c79"},
    {name:"Nick 🐾", subtitle:"Играет в ARC Raiders", color:"#527791", hash:"6f4944ce1cd6bc9848125d6bc82d380853df9253"},
    {name:"koul", subtitle:"В сети", color:"#ab516b"},
    {name:"WARNING", subtitle:"Был в сети вчера", color:"#ac7439"},
    {name:"Raid Night", subtitle:"Группа · 4 участника", color:"#5059a5", group:true},
    {name:"Luna", subtitle:"Приглашение в друзья", color:"#316f69"},
    {name:"Sasha", subtitle:"В сети", color:"#82528b"}
]
const threads = {
    1:["Сегодня на поверхность?", "Да, только закончу задание.", "В 21:00 собираемся у дамбы. Возьми аптечки!"],
    2:["Нашёл отличный маршрут.", "Покажешь вечером?", "Да, скину карту."],
    3:["Сыграем в THE FINALS?", "Давай завтра.", "Договорились!"],
    4:["Кто сегодня с нами?", "Я буду после девяти.", "Отлично, четвёрка в сборе."]
}
function art(id, file) {
    return "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/" + id + "/" + file + ".jpg"
}
function gallery(id) {
    if (id === 1808500)
        return ["1763664f3ea80080867eafa751685b7feec950c8","5188aa2b07920afe9753409ea9fe3d1324cfc294"].map(h => art(id,h+"/ss_"+h+".1920x1080"))
    return [art(id,"library_hero"),art(id,"header"),art(id,"library_600x900")]
}
