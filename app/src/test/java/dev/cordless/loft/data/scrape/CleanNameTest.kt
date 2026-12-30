package dev.cordless.loft.data.scrape

import dev.cordless.loft.data.scrape.NameMark.*
import dev.cordless.loft.data.scrape.Region.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** File names in the styles of the big collections. Only names: there is no game content anywhere in the tests. */
class CleanNameTest {
    @Test
    fun `a shortcut's ending and number are not part of the name`() {
        assertEquals("Star Racer Z-A", cleanFileName("Star Racer Z-A [0100AB00CD00E000].nutshell").title)
        assertEquals("Star Racer Z-A", cleanFileName("Star Racer Z-A [0100AB00CD00E000].NUTSHELL").title)
    }

    private val titles = listOf(
        // No-Intro
        "Super Mario World (USA).sfc" to "Super Mario World",
        "Legend of Zelda, The - A Link to the Past (USA).sfc" to "The Legend of Zelda: A Link to the Past",
        "Legend of Zelda, The - Ocarina of Time (USA) (Rev 2).z64" to "The Legend of Zelda: Ocarina of Time",
        "Pokemon - Red Version (USA, Europe) (SGB Enhanced).gb" to "Pokemon: Red Version",
        "Pokemon - Emerald Version (USA, Europe).gba" to "Pokemon: Emerald Version",
        "Metroid - Zero Mission (Europe) (En,Fr,De,Es,It).gba" to "Metroid: Zero Mission",
        "Chrono Trigger (USA).sfc" to "Chrono Trigger",
        "Castlevania - Aria of Sorrow (USA).gba" to "Castlevania: Aria of Sorrow",
        "Final Fantasy III (USA) (Rev 1).sfc" to "Final Fantasy III",
        "Mega Man X (USA) (Rev 1).sfc" to "Mega Man X",
        "Street Fighter II' - Champion Edition (Japan) (Proto).md" to "Street Fighter II': Champion Edition",
        "Sonic The Hedgehog (USA, Europe).md" to "Sonic The Hedgehog",
        "Sonic The Hedgehog 2 (World) (Rev A).md" to "Sonic The Hedgehog 2",
        "Sonic & Knuckles (World).md" to "Sonic & Knuckles",
        "Dr. Mario (Japan, USA) (En).nes" to "Dr. Mario",
        "Super Mario Bros. 3 (USA) (Rev 1).nes" to "Super Mario Bros. 3",
        "1942 (Japan, USA) (En).nes" to "1942",
        "Kirby & The Amazing Mirror (USA).gba" to "Kirby & The Amazing Mirror",
        "Addams Family, The (USA).sfc" to "The Addams Family",
        "Adventures of Batman & Robin, The (USA).md" to "The Adventures of Batman & Robin",
        "Bug's Life, A (USA).z64" to "A Bug's Life",
        "Lion King, The (Europe).sfc" to "The Lion King",
        "Simpsons, The - Bart vs. the Space Mutants (USA) (Rev 1).nes" to "The Simpsons: Bart vs. the Space Mutants",
        "Mario Kart 64 (Europe) (En,Fr,De) (Rev 1).z64" to "Mario Kart 64",
        "GoldenEye 007 (USA).z64" to "GoldenEye 007",
        "007 - The World Is Not Enough (USA).z64" to "007: The World Is Not Enough",
        "Tetris (World) (Rev 1).gb" to "Tetris",
        "F-Zero X (Japan).z64" to "F-Zero X",
        "Yoshi's Island - Super Mario World 2 (USA).sfc" to "Yoshi's Island: Super Mario World 2",
        "[BIOS] Nintendo Game Boy Boot ROM (World) (Rev 1).gb" to "Nintendo Game Boy Boot ROM",
        "Star Fox 2 (USA, Europe) (Classic Mini, Switch Online).sfc" to "Star Fox 2",
        "Micro Mages (World) (Aftermarket) (Unl).nes" to "Micro Mages",
        "Mother 3 (Japan).gba" to "Mother 3",
        "Advance Wars 2 - Black Hole Rising (USA, Australia).gba" to "Advance Wars 2: Black Hole Rising",
        "Golden Sun - The Lost Age (USA, Europe).gba" to "Golden Sun: The Lost Age",
        "New Super Mario Bros. (USA, Australia).nds" to "New Super Mario Bros.",
        "Kirby Super Star Ultra (USA).nds" to "Kirby Super Star Ultra",
        "Professor Layton and the Curious Village (USA).nds" to "Professor Layton and the Curious Village",
        "Kingdom Hearts - 358-2 Days (USA).nds" to "Kingdom Hearts: 358-2 Days",
        "Mario & Luigi - Bowser's Inside Story (USA) (En,Fr,Es).nds" to "Mario & Luigi: Bowser's Inside Story",
        "Fire Emblem - Awakening (USA) (En,Fr,Es).3ds" to "Fire Emblem: Awakening",
        "Pokemon X (World) (En,Ja,Fr,De,Es,It,Ko).3ds" to "Pokemon X",
        // Redump
        "Final Fantasy VII (USA) (Disc 1).chd" to "Final Fantasy VII",
        "Final Fantasy VII (Europe) (Disc 2) (Rev 1).chd" to "Final Fantasy VII",
        "Metal Gear Solid (USA) (Disc 1) (v1.1).cue" to "Metal Gear Solid",
        "Resident Evil 2 (USA) (Disc 1) (Leon).chd" to "Resident Evil 2",
        "Gran Turismo 2 (USA) (Disc 1) (Arcade Mode) (Rev 2).cue" to "Gran Turismo 2",
        "Castlevania - Symphony of the Night (USA).chd" to "Castlevania: Symphony of the Night",
        "Crash Bandicoot - Warped (USA).chd" to "Crash Bandicoot: Warped",
        "Tony Hawk's Pro Skater 2 (USA) (Rev 1).cue" to "Tony Hawk's Pro Skater 2",
        "Legend of Dragoon, The (USA) (Disc 3).chd" to "The Legend of Dragoon",
        "Driver - You Are the Wheelman (USA) (Rev 1).chd" to "Driver: You Are the Wheelman",
        "Grand Theft Auto - San Andreas (USA) (v3.00).iso" to "Grand Theft Auto: San Andreas",
        "Shadow of the Colossus (USA).iso" to "Shadow of the Colossus",
        "Dragon Quest VIII - Journey of the Cursed King (USA).iso" to "Dragon Quest VIII: Journey of the Cursed King",
        "Persona 4 (Undub) (USA).iso" to "Persona 4",
        "Metroid Prime (USA) (Rev 2).rvz" to "Metroid Prime",
        "Legend of Zelda, The - The Wind Waker (USA, Canada).rvz" to "The Legend of Zelda: The Wind Waker",
        "Resident Evil 4 (USA) (Disc 2).rvz" to "Resident Evil 4",
        "God of War - Chains of Olympus (USA) (En,Fr,Es).iso" to "God of War: Chains of Olympus",
        "Daxter (Europe, Australia) (En,Fr,De,Es,It,Nl,Pt,Sv,No,Da,Fi,Ru).iso" to "Daxter",
        // GoodTools
        "Super Mario World (U) [!].smc" to "Super Mario World",
        "Zelda II - The Adventure of Link (U) (PRG1).nes" to "Zelda II: The Adventure of Link",
        "Contra (U) [!].nes" to "Contra",
        "Final Fantasy V (J) [T+Eng1.10_RPGe].smc" to "Final Fantasy V",
        "Chrono Trigger (J) [T-Fre].smc" to "Chrono Trigger",
        "Super Mario 64 (U) (V1.0) [!].z64" to "Super Mario 64",
        "Pokemon Blue (UE) [S][!].gb" to "Pokemon Blue",
        "Donkey Kong Land (UE) [S][b1].gb" to "Donkey Kong Land",
        "Sonic the Hedgehog (W) (REV01) [!].bin" to "Sonic the Hedgehog",
        "Earthworm Jim (E) (M5) [h1C].bin" to "Earthworm Jim",
        "Tetris (JUE) (V1.1) [!].gb" to "Tetris",
        "Mortal Kombat 3 (4) [!].gen" to "Mortal Kombat 3",
        "Castlevania III - Dracula's Curse (U) [a1].nes" to "Castlevania III: Dracula's Curse",
        "Super Metroid (JU) [!].smc" to "Super Metroid",
        "Bomberman (U) [p1][o2].nes" to "Bomberman",
        "0037 - Super Mario 64 DS (U).nds" to "Super Mario 64 DS",
        "1456 - Pokemon Diamond (U).nds" to "Pokemon Diamond",
        // TOSEC
        "Legend of TOSEC, The (1986)(Devstudio)(US).zip" to "The Legend of TOSEC",
        "Shinobi (1989)(Sega)(US)(en)[!].bin" to "Shinobi",
        "Lemmings v1.1 (1991)(Psygnosis)(EU)(en-fr-de)(Disk 1 of 2).zip" to "Lemmings",
        "Sensible Soccer (demo) (1992)(Renegade).zip" to "Sensible Soccer",
        "Turrican II (1991-02)(Rainbow Arts)(DE)(de)(Side A)[cr].zip" to "Turrican II",
        "Another World (19xx)(Delphine).zip" to "Another World",
        "Monkey Island Rev 1 (1990)(Lucasfilm)(Disk 3 of 8).zip" to "Monkey Island",
        // Other languages
        "Siedler, Die (Germany).nds" to "Die Siedler",
        "Schl\u00fcmpfe, Die (Europe) (En,Fr,De,Es).sfc" to "Die Schl\u00fcmpfe",
        "Schtroumpfs, Les (France).nes" to "Les Schtroumpfs",
        "\u00c9quipe, L' (France).gba" to "L'\u00c9quipe",
        "Pok\u00e9mon - Edici\u00f3n Rojo Fuego (Spain).gba" to "Pok\u00e9mon: Edici\u00f3n Rojo Fuego",
        "Uomo Tigre, L' (Italy).nes" to "L'Uomo Tigre",
        "Caballeros, Los (Spain).nes" to "Los Caballeros",
        // Titles that are not in Latin letters
        "\u30c9\u30e9\u30b4\u30f3\u30af\u30a8\u30b9\u30c8III (Japan).nes" to "\u30c9\u30e9\u30b4\u30f3\u30af\u30a8\u30b9\u30c8III",
        "\u30bc\u30eb\u30c0\u306e\u4f1d\u8aac \uff08Japan\uff09.sfc" to "\u30bc\u30eb\u30c0\u306e\u4f1d\u8aac",
        "\uc2a4\ud0c0\ud06c\ub798\ud504\ud2b8 64 (Korea).z64" to "\uc2a4\ud0c0\ud06c\ub798\ud504\ud2b8 64",
        "\u0422\u0435\u0442\u0440\u0438\u0441 (Russia).nes" to "\u0422\u0435\u0442\u0440\u0438\u0441",
        // By hand
        "super_mario_world_(u)_[!].smc" to "super mario world",
        "Super.Mario.World.(USA).sfc" to "Super Mario World",
        "SLUS_005.94.Metal Gear Solid.chd" to "Metal Gear Solid",
        "SLES-01370 Metal Gear Solid.chd" to "Metal Gear Solid",
        "Final Fantasy IX - Disc 2.chd" to "Final Fantasy IX",
        "Final Fantasy IX CD3.chd" to "Final Fantasy IX",
        "Panzer Dragoon Saga Disc 1 of 4.chd" to "Panzer Dragoon Saga",
        "Sonic CD.chd" to "Sonic CD",
        "Zelda_ Majora's Mask (USA).z64" to "Zelda: Majora's Mask",
        "Halo (Part 2).iso" to "Halo Part 2",
        "Shin Megami Tensei (Persona) Adventures.iso" to "Shin Megami Tensei Persona Adventures",
        "S.T.A.L.K.E.R..iso" to "S.T.A.L.K.E.R.",
        "Chrono   Trigger  .sfc" to "Chrono Trigger",
        "Game (Rev 1 (Beta)).gba" to "Game",
        "Doom {hack}.sfc" to "Doom",
        "Super Mario World" to "Super Mario World",
    )

    @Test fun `file names give clean titles`() {
        assertTrue("${titles.size}", titles.size >= 100)
        val wrong = titles.mapNotNull { (file, title) ->
            cleanFileName(file).title.takeIf { it != title }?.let { "$file: expected <$title> but was <$it>" }
        }
        assertEquals("", wrong.joinToString("\n"))
    }

    @Test fun `regions are read in every style`() {
        fun regions(name: String) = cleanName(name).regions
        assertEquals(setOf(Usa, Europe), regions("A (USA, Europe)"))
        assertEquals(setOf(Japan, Usa, Europe), regions("A (JUE)"))
        assertEquals(setOf(Germany), regions("A (1991)(Maker)(DE)(de)"))
        assertEquals(setOf(Usa, Europe), regions("A (1991)(Maker)(US-EU)"))
        assertEquals(setOf(World), regions("A (W) [!]"))
        assertEquals(setOf(UnitedKingdom), regions("A (UK)"))
        assertEquals(setOf(Korea), regions("A (Korea) (En,Ko)"))
        assertEquals(emptySet<Region>(), regions("A"))
    }

    @Test fun `languages are not countries`() {
        assertEquals(setOf("en", "fr", "de"), cleanName("A (Europe) (En,Fr,De)").languages)
        assertEquals(setOf("pt"), cleanName("A (Brazil) (Pt-BR)").languages)
        assertEquals(setOf("en", "fr"), cleanName("A (1991)(B)(en-fr)").languages)
        assertEquals(setOf(Europe), cleanName("A (Europe) (En,Fr,De)").regions)
    }

    @Test fun `revision, disc and year are read`() {
        assertEquals("2", cleanName("A (USA) (Rev 2)").revision)
        assertEquals("A", cleanName("A (World) (Rev A)").revision)
        assertEquals("1.1", cleanName("A (USA) (v1.1)").revision)
        assertEquals("1.02", cleanName("A v1.02 (1990)(B)").revision)
        assertEquals("01", cleanName("A (W) (REV01)").revision)
        val disk = cleanName("A (1990)(B)(Disk 2 of 4)")
        assertEquals(listOf(2, 4, 1990), listOf(disk.disc, disk.discs, disk.year))
        assertEquals(2, cleanName("A (Disc B)").disc)
        assertEquals(3, cleanName("A CD3").disc)
        assertEquals(null, cleanName("A (Side B)").disc)
        assertEquals(1986, cleanName("A (1986-04-02)(B)").year)
        assertEquals(null, cleanName("A (19xx)(B)").year)
    }

    @Test fun `special versions are marked`() {
        fun marks(name: String) = cleanName(name).marks
        assertEquals(setOf(Prototype), marks("A (USA) (Proto 2)"))
        assertEquals(setOf(Beta), marks("A (USA) (Beta)"))
        assertEquals(setOf(Translation), marks("A (J) [T+Eng]"))
        assertEquals(setOf(Homebrew, Unlicensed), marks("A (World) (Aftermarket) (Unl)"))
        assertEquals(setOf(BadDump), marks("A (U) [b1]"))
        assertEquals(setOf(Hack), marks("A (U) [h1C]"))
        assertEquals(setOf(Bios), marks("[BIOS] A (World)"))
        assertEquals(emptySet<NameMark>(), marks("A (U) [!]"))
    }

    @Test fun `a name of only tags stays as it is`() {
        assertEquals("(USA)", cleanName("(USA)").title)
        assertEquals("[!]", cleanName(" [!] ").title)
        assertEquals("", cleanName("").title)
    }

    @Test fun `odd input neither fails nor takes long`() {
        listOf("(((((", ")))", "[(])", "{", "- - -", ",", ", The", "\u0000", "a".repeat(5_000), "(".repeat(2_000) + ")".repeat(2_000), " - ".repeat(2_000))
            .forEach { cleanName(it) }
    }
}