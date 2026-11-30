package com.faithbridge.v2.bible

/**
 * Los 66 libros (canon protestante) con su código USFM y sus nombres en en, es, pt, fr, ko y zh.
 * El primer nombre de cada idioma es el que se muestra; los demás son variantes que se reconocen.
 * El criollo haitiano no está incluido: sus citas se detectan solo si usan nombres de otro idioma.
 */
object BibleBooks {
    data class Book(val code: String, val names: Map<String, List<String>>) {
        fun displayName(language: String): String =
            names[language]?.first() ?: names[language.substringBefore('-')]?.first() ?: names.getValue("en").first()
    }

    val all: List<Book> = listOf(
        Book("GEN", mapOf("en" to listOf("Genesis"), "es" to listOf("Génesis"), "pt" to listOf("Gênesis"), "fr" to listOf("Genèse"), "ko" to listOf("창세기"), "zh" to listOf("创世记"))),
        Book("EXO", mapOf("en" to listOf("Exodus"), "es" to listOf("Éxodo"), "pt" to listOf("Êxodo"), "fr" to listOf("Exode"), "ko" to listOf("출애굽기"), "zh" to listOf("出埃及记"))),
        Book("LEV", mapOf("en" to listOf("Leviticus"), "es" to listOf("Levítico"), "pt" to listOf("Levítico"), "fr" to listOf("Lévitique"), "ko" to listOf("레위기"), "zh" to listOf("利未记"))),
        Book("NUM", mapOf("en" to listOf("Numbers"), "es" to listOf("Números"), "pt" to listOf("Números"), "fr" to listOf("Nombres"), "ko" to listOf("민수기"), "zh" to listOf("民数记"))),
        Book("DEU", mapOf("en" to listOf("Deuteronomy"), "es" to listOf("Deuteronomio"), "pt" to listOf("Deuteronômio"), "fr" to listOf("Deutéronome"), "ko" to listOf("신명기"), "zh" to listOf("申命记"))),
        Book("JOS", mapOf("en" to listOf("Joshua"), "es" to listOf("Josué"), "pt" to listOf("Josué"), "fr" to listOf("Josué"), "ko" to listOf("여호수아"), "zh" to listOf("约书亚记"))),
        Book("JDG", mapOf("en" to listOf("Judges"), "es" to listOf("Jueces"), "pt" to listOf("Juízes"), "fr" to listOf("Juges"), "ko" to listOf("사사기"), "zh" to listOf("士师记"))),
        Book("RUT", mapOf("en" to listOf("Ruth"), "es" to listOf("Rut"), "pt" to listOf("Rute"), "fr" to listOf("Ruth"), "ko" to listOf("룻기"), "zh" to listOf("路得记"))),
        Book("1SA", mapOf("en" to listOf("1 Samuel"), "es" to listOf("1 Samuel"), "pt" to listOf("1 Samuel"), "fr" to listOf("1 Samuel"), "ko" to listOf("사무엘상"), "zh" to listOf("撒母耳记上"))),
        Book("2SA", mapOf("en" to listOf("2 Samuel"), "es" to listOf("2 Samuel"), "pt" to listOf("2 Samuel"), "fr" to listOf("2 Samuel"), "ko" to listOf("사무엘하"), "zh" to listOf("撒母耳记下"))),
        Book("1KI", mapOf("en" to listOf("1 Kings"), "es" to listOf("1 Reyes"), "pt" to listOf("1 Reis"), "fr" to listOf("1 Rois"), "ko" to listOf("열왕기상"), "zh" to listOf("列王纪上"))),
        Book("2KI", mapOf("en" to listOf("2 Kings"), "es" to listOf("2 Reyes"), "pt" to listOf("2 Reis"), "fr" to listOf("2 Rois"), "ko" to listOf("열왕기하"), "zh" to listOf("列王纪下"))),
        Book("1CH", mapOf("en" to listOf("1 Chronicles"), "es" to listOf("1 Crónicas"), "pt" to listOf("1 Crônicas"), "fr" to listOf("1 Chroniques"), "ko" to listOf("역대상"), "zh" to listOf("历代志上"))),
        Book("2CH", mapOf("en" to listOf("2 Chronicles"), "es" to listOf("2 Crónicas"), "pt" to listOf("2 Crônicas"), "fr" to listOf("2 Chroniques"), "ko" to listOf("역대하"), "zh" to listOf("历代志下"))),
        Book("EZR", mapOf("en" to listOf("Ezra"), "es" to listOf("Esdras"), "pt" to listOf("Esdras"), "fr" to listOf("Esdras"), "ko" to listOf("에스라"), "zh" to listOf("以斯拉记"))),
        Book("NEH", mapOf("en" to listOf("Nehemiah"), "es" to listOf("Nehemías"), "pt" to listOf("Neemias"), "fr" to listOf("Néhémie"), "ko" to listOf("느헤미야"), "zh" to listOf("尼希米记"))),
        Book("EST", mapOf("en" to listOf("Esther"), "es" to listOf("Ester"), "pt" to listOf("Ester"), "fr" to listOf("Esther"), "ko" to listOf("에스더"), "zh" to listOf("以斯帖记"))),
        Book("JOB", mapOf("en" to listOf("Job"), "es" to listOf("Job"), "pt" to listOf("Jó"), "fr" to listOf("Job"), "ko" to listOf("욥기"), "zh" to listOf("约伯记"))),
        Book("PSA", mapOf("en" to listOf("Psalms", "Psalm"), "es" to listOf("Salmos", "Salmo"), "pt" to listOf("Salmos", "Salmo"), "fr" to listOf("Psaumes", "Psaume"), "ko" to listOf("시편"), "zh" to listOf("诗篇"))),
        Book("PRO", mapOf("en" to listOf("Proverbs"), "es" to listOf("Proverbios"), "pt" to listOf("Provérbios"), "fr" to listOf("Proverbes"), "ko" to listOf("잠언"), "zh" to listOf("箴言"))),
        Book("ECC", mapOf("en" to listOf("Ecclesiastes"), "es" to listOf("Eclesiastés"), "pt" to listOf("Eclesiastes"), "fr" to listOf("Ecclésiaste"), "ko" to listOf("전도서"), "zh" to listOf("传道书"))),
        Book("SNG", mapOf("en" to listOf("Song of Songs", "Song of Solomon"), "es" to listOf("Cantares", "Cantar de los Cantares"), "pt" to listOf("Cânticos", "Cantares"), "fr" to listOf("Cantique des cantiques", "Cantique des Cantiques"), "ko" to listOf("아가"), "zh" to listOf("雅歌"))),
        Book("ISA", mapOf("en" to listOf("Isaiah"), "es" to listOf("Isaías"), "pt" to listOf("Isaías"), "fr" to listOf("Ésaïe", "Isaïe"), "ko" to listOf("이사야"), "zh" to listOf("以赛亚书"))),
        Book("JER", mapOf("en" to listOf("Jeremiah"), "es" to listOf("Jeremías"), "pt" to listOf("Jeremias"), "fr" to listOf("Jérémie"), "ko" to listOf("예레미야"), "zh" to listOf("耶利米书"))),
        Book("LAM", mapOf("en" to listOf("Lamentations"), "es" to listOf("Lamentaciones"), "pt" to listOf("Lamentações"), "fr" to listOf("Lamentations"), "ko" to listOf("예레미야애가"), "zh" to listOf("耶利米哀歌"))),
        Book("EZK", mapOf("en" to listOf("Ezekiel"), "es" to listOf("Ezequiel"), "pt" to listOf("Ezequiel"), "fr" to listOf("Ézéchiel"), "ko" to listOf("에스겔"), "zh" to listOf("以西结书"))),
        Book("DAN", mapOf("en" to listOf("Daniel"), "es" to listOf("Daniel"), "pt" to listOf("Daniel"), "fr" to listOf("Daniel"), "ko" to listOf("다니엘"), "zh" to listOf("但以理书"))),
        Book("HOS", mapOf("en" to listOf("Hosea"), "es" to listOf("Oseas"), "pt" to listOf("Oséias", "Oseias"), "fr" to listOf("Osée"), "ko" to listOf("호세아"), "zh" to listOf("何西阿书"))),
        Book("JOL", mapOf("en" to listOf("Joel"), "es" to listOf("Joel"), "pt" to listOf("Joel"), "fr" to listOf("Joël"), "ko" to listOf("요엘"), "zh" to listOf("约珥书"))),
        Book("AMO", mapOf("en" to listOf("Amos"), "es" to listOf("Amós"), "pt" to listOf("Amós"), "fr" to listOf("Amos"), "ko" to listOf("아모스"), "zh" to listOf("阿摩司书"))),
        Book("OBA", mapOf("en" to listOf("Obadiah"), "es" to listOf("Abdías"), "pt" to listOf("Obadias"), "fr" to listOf("Abdias"), "ko" to listOf("오바댜"), "zh" to listOf("俄巴底亚书"))),
        Book("JON", mapOf("en" to listOf("Jonah"), "es" to listOf("Jonás"), "pt" to listOf("Jonas"), "fr" to listOf("Jonas"), "ko" to listOf("요나"), "zh" to listOf("约拿书"))),
        Book("MIC", mapOf("en" to listOf("Micah"), "es" to listOf("Miqueas"), "pt" to listOf("Miquéias", "Miqueias"), "fr" to listOf("Michée"), "ko" to listOf("미가"), "zh" to listOf("弥迦书"))),
        Book("NAM", mapOf("en" to listOf("Nahum"), "es" to listOf("Nahúm"), "pt" to listOf("Naum"), "fr" to listOf("Nahum"), "ko" to listOf("나훔"), "zh" to listOf("那鸿书"))),
        Book("HAB", mapOf("en" to listOf("Habakkuk"), "es" to listOf("Habacuc"), "pt" to listOf("Habacuque"), "fr" to listOf("Habacuc"), "ko" to listOf("하박국"), "zh" to listOf("哈巴谷书"))),
        Book("ZEP", mapOf("en" to listOf("Zephaniah"), "es" to listOf("Sofonías"), "pt" to listOf("Sofonias"), "fr" to listOf("Sophonie"), "ko" to listOf("스바냐"), "zh" to listOf("西番雅书"))),
        Book("HAG", mapOf("en" to listOf("Haggai"), "es" to listOf("Hageo"), "pt" to listOf("Ageu"), "fr" to listOf("Aggée"), "ko" to listOf("학개"), "zh" to listOf("哈该书"))),
        Book("ZEC", mapOf("en" to listOf("Zechariah"), "es" to listOf("Zacarías"), "pt" to listOf("Zacarias"), "fr" to listOf("Zacharie"), "ko" to listOf("스가랴"), "zh" to listOf("撒迦利亚书"))),
        Book("MAL", mapOf("en" to listOf("Malachi"), "es" to listOf("Malaquías"), "pt" to listOf("Malaquias"), "fr" to listOf("Malachie"), "ko" to listOf("말라기"), "zh" to listOf("玛拉基书"))),
        Book("MAT", mapOf("en" to listOf("Matthew"), "es" to listOf("Mateo"), "pt" to listOf("Mateus"), "fr" to listOf("Matthieu"), "ko" to listOf("마태복음"), "zh" to listOf("马太福音"))),
        Book("MRK", mapOf("en" to listOf("Mark"), "es" to listOf("Marcos"), "pt" to listOf("Marcos"), "fr" to listOf("Marc"), "ko" to listOf("마가복음"), "zh" to listOf("马可福音"))),
        Book("LUK", mapOf("en" to listOf("Luke"), "es" to listOf("Lucas"), "pt" to listOf("Lucas"), "fr" to listOf("Luc"), "ko" to listOf("누가복음"), "zh" to listOf("路加福音"))),
        Book("JHN", mapOf("en" to listOf("John"), "es" to listOf("Juan"), "pt" to listOf("João"), "fr" to listOf("Jean"), "ko" to listOf("요한복음"), "zh" to listOf("约翰福音"))),
        Book("ACT", mapOf("en" to listOf("Acts"), "es" to listOf("Hechos"), "pt" to listOf("Atos"), "fr" to listOf("Actes"), "ko" to listOf("사도행전"), "zh" to listOf("使徒行传"))),
        Book("ROM", mapOf("en" to listOf("Romans"), "es" to listOf("Romanos"), "pt" to listOf("Romanos"), "fr" to listOf("Romains"), "ko" to listOf("로마서"), "zh" to listOf("罗马书"))),
        Book("1CO", mapOf("en" to listOf("1 Corinthians"), "es" to listOf("1 Corintios"), "pt" to listOf("1 Coríntios"), "fr" to listOf("1 Corinthiens"), "ko" to listOf("고린도전서"), "zh" to listOf("哥林多前书"))),
        Book("2CO", mapOf("en" to listOf("2 Corinthians"), "es" to listOf("2 Corintios"), "pt" to listOf("2 Coríntios"), "fr" to listOf("2 Corinthiens"), "ko" to listOf("고린도후서"), "zh" to listOf("哥林多后书"))),
        Book("GAL", mapOf("en" to listOf("Galatians"), "es" to listOf("Gálatas"), "pt" to listOf("Gálatas"), "fr" to listOf("Galates"), "ko" to listOf("갈라디아서"), "zh" to listOf("加拉太书"))),
        Book("EPH", mapOf("en" to listOf("Ephesians"), "es" to listOf("Efesios"), "pt" to listOf("Efésios"), "fr" to listOf("Éphésiens"), "ko" to listOf("에베소서"), "zh" to listOf("以弗所书"))),
        Book("PHP", mapOf("en" to listOf("Philippians"), "es" to listOf("Filipenses"), "pt" to listOf("Filipenses"), "fr" to listOf("Philippiens"), "ko" to listOf("빌립보서"), "zh" to listOf("腓立比书"))),
        Book("COL", mapOf("en" to listOf("Colossians"), "es" to listOf("Colosenses"), "pt" to listOf("Colossenses"), "fr" to listOf("Colossiens"), "ko" to listOf("골로새서"), "zh" to listOf("歌罗西书"))),
        Book("1TH", mapOf("en" to listOf("1 Thessalonians"), "es" to listOf("1 Tesalonicenses"), "pt" to listOf("1 Tessalonicenses"), "fr" to listOf("1 Thessaloniciens"), "ko" to listOf("데살로니가전서"), "zh" to listOf("帖撒罗尼迦前书"))),
        Book("2TH", mapOf("en" to listOf("2 Thessalonians"), "es" to listOf("2 Tesalonicenses"), "pt" to listOf("2 Tessalonicenses"), "fr" to listOf("2 Thessaloniciens"), "ko" to listOf("데살로니가후서"), "zh" to listOf("帖撒罗尼迦后书"))),
        Book("1TI", mapOf("en" to listOf("1 Timothy"), "es" to listOf("1 Timoteo"), "pt" to listOf("1 Timóteo"), "fr" to listOf("1 Timothée"), "ko" to listOf("디모데전서"), "zh" to listOf("提摩太前书"))),
        Book("2TI", mapOf("en" to listOf("2 Timothy"), "es" to listOf("2 Timoteo"), "pt" to listOf("2 Timóteo"), "fr" to listOf("2 Timothée"), "ko" to listOf("디모데후서"), "zh" to listOf("提摩太后书"))),
        Book("TIT", mapOf("en" to listOf("Titus"), "es" to listOf("Tito"), "pt" to listOf("Tito"), "fr" to listOf("Tite"), "ko" to listOf("디도서"), "zh" to listOf("提多书"))),
        Book("PHM", mapOf("en" to listOf("Philemon"), "es" to listOf("Filemón"), "pt" to listOf("Filemom"), "fr" to listOf("Philémon"), "ko" to listOf("빌레몬서"), "zh" to listOf("腓利门书"))),
        Book("HEB", mapOf("en" to listOf("Hebrews"), "es" to listOf("Hebreos"), "pt" to listOf("Hebreus"), "fr" to listOf("Hébreux"), "ko" to listOf("히브리서"), "zh" to listOf("希伯来书"))),
        Book("JAS", mapOf("en" to listOf("James"), "es" to listOf("Santiago"), "pt" to listOf("Tiago"), "fr" to listOf("Jacques"), "ko" to listOf("야고보서"), "zh" to listOf("雅各书"))),
        Book("1PE", mapOf("en" to listOf("1 Peter"), "es" to listOf("1 Pedro"), "pt" to listOf("1 Pedro"), "fr" to listOf("1 Pierre"), "ko" to listOf("베드로전서"), "zh" to listOf("彼得前书"))),
        Book("2PE", mapOf("en" to listOf("2 Peter"), "es" to listOf("2 Pedro"), "pt" to listOf("2 Pedro"), "fr" to listOf("2 Pierre"), "ko" to listOf("베드로후서"), "zh" to listOf("彼得后书"))),
        Book("1JN", mapOf("en" to listOf("1 John"), "es" to listOf("1 Juan"), "pt" to listOf("1 João"), "fr" to listOf("1 Jean"), "ko" to listOf("요한일서"), "zh" to listOf("约翰一书"))),
        Book("2JN", mapOf("en" to listOf("2 John"), "es" to listOf("2 Juan"), "pt" to listOf("2 João"), "fr" to listOf("2 Jean"), "ko" to listOf("요한이서"), "zh" to listOf("约翰二书"))),
        Book("3JN", mapOf("en" to listOf("3 John"), "es" to listOf("3 Juan"), "pt" to listOf("3 João"), "fr" to listOf("3 Jean"), "ko" to listOf("요한삼서"), "zh" to listOf("约翰三书"))),
        Book("JUD", mapOf("en" to listOf("Jude"), "es" to listOf("Judas"), "pt" to listOf("Judas"), "fr" to listOf("Jude"), "ko" to listOf("유다서"), "zh" to listOf("犹大书"))),
        Book("REV", mapOf("en" to listOf("Revelation"), "es" to listOf("Apocalipsis"), "pt" to listOf("Apocalipse"), "fr" to listOf("Apocalypse"), "ko" to listOf("요한계시록"), "zh" to listOf("启示录"))),
    )

    private val byCode = all.associateBy { it.code }

    fun byCode(code: String): Book? = byCode[code]
}
