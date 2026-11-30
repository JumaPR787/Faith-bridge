package com.faithbridge.v2.glossary

/**
 * Glosario inicial: conceptos y nombres bíblicos frecuentes en los 7 idiomas
 * (es, en, pt, fr, ht, ko, zh). Es editable desde la app. Las formas en criollo haitiano,
 * coreano y chino siguen el uso habitual de sus Biblias protestantes más difundidas;
 * conviene que alguien de cada comunidad las revise antes de usarlas en público.
 */
object DefaultGlossary {
    data class Seed(val key: String, val terms: Map<String, String>)

    private fun s(key: String, es: String, en: String, pt: String, fr: String, ht: String, ko: String, zh: String) =
        Seed(key, mapOf("es" to es, "en" to en, "pt" to pt, "fr" to fr, "ht" to ht, "ko" to ko, "zh" to zh))

    val entries: List<Seed> = listOf(
        s("god", "Dios", "God", "Deus", "Dieu", "Bondye", "하나님", "上帝"),
        s("lord", "Señor", "Lord", "Senhor", "Seigneur", "Senyè", "주님", "主"),
        s("jesus_christ", "Jesucristo", "Jesus Christ", "Jesus Cristo", "Jésus-Christ", "Jezikri", "예수 그리스도", "耶稣基督"),
        s("jesus", "Jesús", "Jesus", "Jesus", "Jésus", "Jezi", "예수", "耶稣"),
        s("holy_spirit", "Espíritu Santo", "Holy Spirit", "Espírito Santo", "Saint-Esprit", "Sentespri", "성령", "圣灵"),
        s("grace", "gracia", "grace", "graça", "grâce", "gras", "은혜", "恩典"),
        s("salvation", "salvación", "salvation", "salvação", "salut", "delivrans", "구원", "救恩"),
        s("gospel", "evangelio", "gospel", "evangelho", "Évangile", "bon nouvèl", "복음", "福音"),
        s("faith", "fe", "faith", "fé", "foi", "lafwa", "믿음", "信心"),
        s("sin", "pecado", "sin", "pecado", "péché", "peche", "죄", "罪"),
        s("repentance", "arrepentimiento", "repentance", "arrependimento", "repentance", "repantans", "회개", "悔改"),
        s("prayer", "oración", "prayer", "oração", "prière", "lapriyè", "기도", "祷告"),
        s("worship", "adoración", "worship", "adoração", "adoration", "adorasyon", "예배", "敬拜"),
        s("praise", "alabanza", "praise", "louvor", "louange", "lwanj", "찬양", "赞美"),
        s("blessing", "bendición", "blessing", "bênção", "bénédiction", "benediksyon", "축복", "祝福"),
        s("cross", "cruz", "cross", "cruz", "croix", "kwa", "십자가", "十字架"),
        s("resurrection", "resurrección", "resurrection", "ressurreição", "résurrection", "rezirèksyon", "부활", "复活"),
        s("kingdom_of_god", "reino de Dios", "kingdom of God", "reino de Deus", "royaume de Dieu", "wayòm Bondye", "하나님의 나라", "神的国"),
        s("church", "iglesia", "church", "igreja", "Église", "legliz", "교회", "教会"),
        s("pastor", "pastor", "pastor", "pastor", "pasteur", "pastè", "목사", "牧师"),
        s("bible", "Biblia", "Bible", "Bíblia", "Bible", "Bib", "성경", "圣经"),
        s("scripture", "Escritura", "Scripture", "Escritura", "Écriture", "Ekriti", "말씀", "经文"),
        s("baptism", "bautismo", "baptism", "batismo", "baptême", "batèm", "세례", "洗礼"),
        s("lords_supper", "Santa Cena", "Lord's Supper", "Santa Ceia", "sainte cène", "Sentsèn", "성찬", "圣餐"),
        s("amen", "amén", "amen", "amém", "amen", "amèn", "아멘", "阿们"),
        s("hallelujah", "aleluya", "hallelujah", "aleluia", "alléluia", "alelouya", "할렐루야", "哈利路亚"),
        s("moses", "Moisés", "Moses", "Moisés", "Moïse", "Moyiz", "모세", "摩西"),
        s("abraham", "Abraham", "Abraham", "Abraão", "Abraham", "Abraram", "아브라함", "亚伯拉罕"),
        s("david", "David", "David", "Davi", "David", "David", "다윗", "大卫"),
        s("paul", "Pablo", "Paul", "Paulo", "Paul", "Pòl", "바울", "保罗"),
        s("peter", "Pedro", "Peter", "Pedro", "Pierre", "Pyè", "베드로", "彼得"),
        s("isaiah", "Isaías", "Isaiah", "Isaías", "Ésaïe", "Ezayi", "이사야", "以赛亚"),
    )
}
