package com.example.ui.theme

import androidx.annotation.FontRes
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontWeight
import com.example.R
import java.util.concurrent.ConcurrentHashMap

enum class AppFontCategory(val label: String) {
    ALL("All"),
    SANS("Sans Serif"),
    GEOMETRIC("Geometric"),
    SERIF("Editorial Serif"),
    ROUNDED("Rounded"),
    DISPLAY("Display"),
    MONO("Monospace"),
    SCRIPT("Signature")
}

data class AppFontOption(
    val id: String,
    val displayName: String,
    val category: AppFontCategory,
    @FontRes val fontRes: Int
)

/**
 * 120 bundled local Google Fonts (in res/font) — zero network dependency, instant live switching.
 */
object AppFontCatalog {

    const val DEFAULT_FONT_ID = "plus_jakarta_sans"

    private val familyCache = ConcurrentHashMap<String, FontFamily>()

    val allFonts: List<AppFontOption> = listOf(
        // Clean Professional Sans-Serif (34)
        AppFontOption("plus_jakarta_sans", "Plus Jakarta Sans", AppFontCategory.SANS, R.font.plus_jakarta_sans),
        AppFontOption("inter", "Inter", AppFontCategory.SANS, R.font.inter),
        AppFontOption("roboto", "Roboto", AppFontCategory.SANS, R.font.roboto),
        AppFontOption("open_sans", "Open Sans", AppFontCategory.SANS, R.font.open_sans),
        AppFontOption("lato", "Lato", AppFontCategory.SANS, R.font.lato),
        AppFontOption("dm_sans", "DM Sans", AppFontCategory.SANS, R.font.dm_sans),
        AppFontOption("manrope", "Manrope", AppFontCategory.SANS, R.font.manrope),
        AppFontOption("work_sans", "Work Sans", AppFontCategory.SANS, R.font.work_sans),
        AppFontOption("source_sans_3", "Source Sans 3", AppFontCategory.SANS, R.font.source_sans_3),
        AppFontOption("ibm_plex_sans", "IBM Plex Sans", AppFontCategory.SANS, R.font.ibm_plex_sans),
        AppFontOption("noto_sans", "Noto Sans", AppFontCategory.SANS, R.font.noto_sans),
        AppFontOption("fira_sans", "Fira Sans", AppFontCategory.SANS, R.font.fira_sans),
        AppFontOption("pt_sans", "PT Sans", AppFontCategory.SANS, R.font.pt_sans),
        AppFontOption("public_sans", "Public Sans", AppFontCategory.SANS, R.font.public_sans),
        AppFontOption("instrument_sans", "Instrument Sans", AppFontCategory.SANS, R.font.instrument_sans),
        AppFontOption("albert_sans", "Albert Sans", AppFontCategory.SANS, R.font.albert_sans),
        AppFontOption("figtree", "Figtree", AppFontCategory.SANS, R.font.figtree),
        AppFontOption("onest", "Onest", AppFontCategory.SANS, R.font.onest),
        AppFontOption("schibsted_grotesk", "Schibsted Grotesk", AppFontCategory.SANS, R.font.schibsted_grotesk),
        AppFontOption("commissioner", "Commissioner", AppFontCategory.SANS, R.font.commissioner),
        AppFontOption("be_vietnam_pro", "Be Vietnam Pro", AppFontCategory.SANS, R.font.be_vietnam_pro),
        AppFontOption("red_hat_text", "Red Hat Text", AppFontCategory.SANS, R.font.red_hat_text),
        AppFontOption("libre_franklin", "Libre Franklin", AppFontCategory.SANS, R.font.libre_franklin),
        AppFontOption("karla", "Karla", AppFontCategory.SANS, R.font.karla),
        AppFontOption("barlow", "Barlow", AppFontCategory.SANS, R.font.barlow),
        AppFontOption("cabin", "Cabin", AppFontCategory.SANS, R.font.cabin),
        AppFontOption("arimo", "Arimo", AppFontCategory.SANS, R.font.arimo),
        AppFontOption("hind", "Hind", AppFontCategory.SANS, R.font.hind),
        AppFontOption("mukta", "Mukta", AppFontCategory.SANS, R.font.mukta),
        AppFontOption("assistant", "Assistant", AppFontCategory.SANS, R.font.assistant),
        AppFontOption("heebo", "Heebo", AppFontCategory.SANS, R.font.heebo),
        AppFontOption("asap", "Asap", AppFontCategory.SANS, R.font.asap),
        AppFontOption("sarabun", "Sarabun", AppFontCategory.SANS, R.font.sarabun),
        AppFontOption("alegreya_sans", "Alegreya Sans", AppFontCategory.SANS, R.font.alegreya_sans),

        // Modern Geometric (26)
        AppFontOption("poppins", "Poppins", AppFontCategory.GEOMETRIC, R.font.poppins),
        AppFontOption("montserrat", "Montserrat", AppFontCategory.GEOMETRIC, R.font.montserrat),
        AppFontOption("outfit", "Outfit", AppFontCategory.GEOMETRIC, R.font.outfit),
        AppFontOption("urbanist", "Urbanist", AppFontCategory.GEOMETRIC, R.font.urbanist),
        AppFontOption("sora", "Sora", AppFontCategory.GEOMETRIC, R.font.sora),
        AppFontOption("space_grotesk", "Space Grotesk", AppFontCategory.GEOMETRIC, R.font.space_grotesk),
        AppFontOption("raleway", "Raleway", AppFontCategory.GEOMETRIC, R.font.raleway),
        AppFontOption("jost", "Jost", AppFontCategory.GEOMETRIC, R.font.jost),
        AppFontOption("lexend", "Lexend", AppFontCategory.GEOMETRIC, R.font.lexend),
        AppFontOption("epilogue", "Epilogue", AppFontCategory.GEOMETRIC, R.font.epilogue),
        AppFontOption("red_hat_display", "Red Hat Display", AppFontCategory.GEOMETRIC, R.font.red_hat_display),
        AppFontOption("bricolage_grotesque", "Bricolage Grotesque", AppFontCategory.GEOMETRIC, R.font.bricolage_grotesque),
        AppFontOption("readex_pro", "Readex Pro", AppFontCategory.GEOMETRIC, R.font.readex_pro),
        AppFontOption("kumbh_sans", "Kumbh Sans", AppFontCategory.GEOMETRIC, R.font.kumbh_sans),
        AppFontOption("sen", "Sen", AppFontCategory.GEOMETRIC, R.font.sen),
        AppFontOption("questrial", "Questrial", AppFontCategory.GEOMETRIC, R.font.questrial),
        AppFontOption("josefin_sans", "Josefin Sans", AppFontCategory.GEOMETRIC, R.font.josefin_sans),
        AppFontOption("mulish", "Mulish", AppFontCategory.GEOMETRIC, R.font.mulish),
        AppFontOption("ubuntu", "Ubuntu", AppFontCategory.GEOMETRIC, R.font.ubuntu),
        AppFontOption("exo_2", "Exo 2", AppFontCategory.GEOMETRIC, R.font.exo_2),
        AppFontOption("titillium_web", "Titillium Web", AppFontCategory.GEOMETRIC, R.font.titillium_web),
        AppFontOption("kanit", "Kanit", AppFontCategory.GEOMETRIC, R.font.kanit),
        AppFontOption("prompt", "Prompt", AppFontCategory.GEOMETRIC, R.font.prompt),
        AppFontOption("archivo", "Archivo", AppFontCategory.GEOMETRIC, R.font.archivo),
        AppFontOption("archivo_narrow", "Archivo Narrow", AppFontCategory.GEOMETRIC, R.font.archivo_narrow),
        AppFontOption("roboto_condensed", "Roboto Condensed", AppFontCategory.GEOMETRIC, R.font.roboto_condensed),

        // Editorial & Luxury Serif (26)
        AppFontOption("playfair_display", "Playfair Display", AppFontCategory.SERIF, R.font.playfair_display),
        AppFontOption("merriweather", "Merriweather", AppFontCategory.SERIF, R.font.merriweather),
        AppFontOption("lora", "Lora", AppFontCategory.SERIF, R.font.lora),
        AppFontOption("dm_serif_display", "DM Serif Display", AppFontCategory.SERIF, R.font.dm_serif_display),
        AppFontOption("fraunces", "Fraunces", AppFontCategory.SERIF, R.font.fraunces),
        AppFontOption("newsreader", "Newsreader", AppFontCategory.SERIF, R.font.newsreader),
        AppFontOption("literata", "Literata", AppFontCategory.SERIF, R.font.literata),
        AppFontOption("libre_baskerville", "Libre Baskerville", AppFontCategory.SERIF, R.font.libre_baskerville),
        AppFontOption("baskervville", "Baskervville", AppFontCategory.SERIF, R.font.baskervville),
        AppFontOption("crimson_pro", "Crimson Pro", AppFontCategory.SERIF, R.font.crimson_pro),
        AppFontOption("cormorant_garamond", "Cormorant Garamond", AppFontCategory.SERIF, R.font.cormorant_garamond),
        AppFontOption("eb_garamond", "EB Garamond", AppFontCategory.SERIF, R.font.eb_garamond),
        AppFontOption("ibm_plex_serif", "IBM Plex Serif", AppFontCategory.SERIF, R.font.ibm_plex_serif),
        AppFontOption("pt_serif", "PT Serif", AppFontCategory.SERIF, R.font.pt_serif),
        AppFontOption("noto_serif", "Noto Serif", AppFontCategory.SERIF, R.font.noto_serif),
        AppFontOption("bitter", "Bitter", AppFontCategory.SERIF, R.font.bitter),
        AppFontOption("arvo", "Arvo", AppFontCategory.SERIF, R.font.arvo),
        AppFontOption("roboto_slab", "Roboto Slab", AppFontCategory.SERIF, R.font.roboto_slab),
        AppFontOption("rokkitt", "Rokkitt", AppFontCategory.SERIF, R.font.rokkitt),
        AppFontOption("vollkorn", "Vollkorn", AppFontCategory.SERIF, R.font.vollkorn),
        AppFontOption("domine", "Domine", AppFontCategory.SERIF, R.font.domine),
        AppFontOption("spectral", "Spectral", AppFontCategory.SERIF, R.font.spectral),
        AppFontOption("cardo", "Cardo", AppFontCategory.SERIF, R.font.cardo),
        AppFontOption("alegreya", "Alegreya", AppFontCategory.SERIF, R.font.alegreya),
        AppFontOption("tinos", "Tinos", AppFontCategory.SERIF, R.font.tinos),
        AppFontOption("marcellus", "Marcellus", AppFontCategory.SERIF, R.font.marcellus),

        // Friendly Rounded (10)
        AppFontOption("nunito", "Nunito", AppFontCategory.ROUNDED, R.font.nunito),
        AppFontOption("nunito_sans", "Nunito Sans", AppFontCategory.ROUNDED, R.font.nunito_sans),
        AppFontOption("rubik", "Rubik", AppFontCategory.ROUNDED, R.font.rubik),
        AppFontOption("quicksand", "Quicksand", AppFontCategory.ROUNDED, R.font.quicksand),
        AppFontOption("comfortaa", "Comfortaa", AppFontCategory.ROUNDED, R.font.comfortaa),
        AppFontOption("varela_round", "Varela Round", AppFontCategory.ROUNDED, R.font.varela_round),
        AppFontOption("fredoka", "Fredoka", AppFontCategory.ROUNDED, R.font.fredoka),
        AppFontOption("baloo_2", "Baloo 2", AppFontCategory.ROUNDED, R.font.baloo_2),
        AppFontOption("dosis", "Dosis", AppFontCategory.ROUNDED, R.font.dosis),
        AppFontOption("signika", "Signika", AppFontCategory.ROUNDED, R.font.signika),

        // Bold & Editorial Display (10)
        AppFontOption("cinzel", "Cinzel", AppFontCategory.DISPLAY, R.font.cinzel),
        AppFontOption("prata", "Prata", AppFontCategory.DISPLAY, R.font.prata),
        AppFontOption("bodoni_moda", "Bodoni Moda", AppFontCategory.DISPLAY, R.font.bodoni_moda),
        AppFontOption("abril_fatface", "Abril Fatface", AppFontCategory.DISPLAY, R.font.abril_fatface),
        AppFontOption("syne", "Syne", AppFontCategory.DISPLAY, R.font.syne),
        AppFontOption("chakra_petch", "Chakra Petch", AppFontCategory.DISPLAY, R.font.chakra_petch),
        AppFontOption("oswald", "Oswald", AppFontCategory.DISPLAY, R.font.oswald),
        AppFontOption("bebas_neue", "Bebas Neue", AppFontCategory.DISPLAY, R.font.bebas_neue),
        AppFontOption("anton", "Anton", AppFontCategory.DISPLAY, R.font.anton),
        AppFontOption("catamaran", "Catamaran", AppFontCategory.DISPLAY, R.font.catamaran),

        // Precision Financial Monospace (8)
        AppFontOption("jetbrains_mono", "JetBrains Mono", AppFontCategory.MONO, R.font.jetbrains_mono),
        AppFontOption("fira_code", "Fira Code", AppFontCategory.MONO, R.font.fira_code),
        AppFontOption("ibm_plex_mono", "IBM Plex Mono", AppFontCategory.MONO, R.font.ibm_plex_mono),
        AppFontOption("roboto_mono", "Roboto Mono", AppFontCategory.MONO, R.font.roboto_mono),
        AppFontOption("source_code_pro", "Source Code Pro", AppFontCategory.MONO, R.font.source_code_pro),
        AppFontOption("space_mono", "Space Mono", AppFontCategory.MONO, R.font.space_mono),
        AppFontOption("inconsolata", "Inconsolata", AppFontCategory.MONO, R.font.inconsolata),
        AppFontOption("courier_prime", "Courier Prime", AppFontCategory.MONO, R.font.courier_prime),

        // Signature & Calligraphy (6)
        AppFontOption("dancing_script", "Dancing Script", AppFontCategory.SCRIPT, R.font.dancing_script),
        AppFontOption("pacifico", "Pacifico", AppFontCategory.SCRIPT, R.font.pacifico),
        AppFontOption("caveat", "Caveat", AppFontCategory.SCRIPT, R.font.caveat),
        AppFontOption("satisfy", "Satisfy", AppFontCategory.SCRIPT, R.font.satisfy),
        AppFontOption("great_vibes", "Great Vibes", AppFontCategory.SCRIPT, R.font.great_vibes),
        AppFontOption("sacramento", "Sacramento", AppFontCategory.SCRIPT, R.font.sacramento)
    )

    fun resolveOption(fontId: String): AppFontOption =
        allFonts.firstOrNull { it.id == fontId } ?: allFonts.first()

    fun resolveFontFamily(fontId: String): FontFamily {
        val option = resolveOption(fontId)
        return familyCache.getOrPut(option.id) {
            FontFamily(
                Font(
                    resId = option.fontRes,
                    weight = FontWeight.Normal,
                    loadingStrategy = FontLoadingStrategy.Async
                )
            )
        }
    }
}
