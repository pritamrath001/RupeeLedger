package com.example.ui.components

data class ClickSoundOption(
    val id: String,
    val name: String,
    val subtitle: String,
    val tag: String
)

data class ClickAnimationOption(
    val id: String,
    val name: String,
    val subtitle: String,
    val tag: String
)

/**
 * 12 soft, pleasant synthesized UI click sounds.
 */
object ClickSoundCatalog {
    const val DEFAULT_ID = "crystal_bubble"

    val allSounds: List<ClickSoundOption> = listOf(
        ClickSoundOption("crystal_bubble", "Crystal Bubble", "Soft upward glassy pop", "Signature"),
        ClickSoundOption("marimba_tap", "Wood Marimba", "Warm organic wooden note", "Warm"),
        ClickSoundOption("water_drop", "Water Droplet", "Gentle liquid plop", "Nature"),
        ClickSoundOption("soft_tick", "Minimal Tick", "Ultra-subtle Swiss watch click", "Minimal"),
        ClickSoundOption("kalimba_pluck", "Kalimba Pluck", "Delicate thumb-piano chime", "Melodic"),
        ClickSoundOption("velvet_pop", "Velvet Pop", "Rounded soft low-tone pop", "Soothing"),
        ClickSoundOption("bell_shimmer", "Silver Bell", "Airy light chime sparkle", "Bright"),
        ClickSoundOption("bamboo_clack", "Bamboo Knock", "Hollow Zen bamboo tap", "Zen"),
        ClickSoundOption("harp_note", "Harp Glint", "Soft plucked string harmonic", "Classic"),
        ClickSoundOption("coin_clink", "Rupee Clink", "Refined subtle metallic ping", "Finance"),
        ClickSoundOption("silk_snap", "Silk Snap", "Crisp airy feather snap", "Crisp"),
        ClickSoundOption("zen_chime", "Zen Bowl", "Calm harmonic singing ping", "Calm")
    )

    fun resolve(id: String): ClickSoundOption =
        allSounds.firstOrNull { it.id == id } ?: allSounds.first()
}

/**
 * 12 distinctive tactile click animations rendered on tap.
 */
object ClickAnimationCatalog {
    const val DEFAULT_ID = "sparkle_burst"

    val allAnimations: List<ClickAnimationOption> = listOf(
        ClickAnimationOption("sparkle_burst", "Sparkle Burst", "Luminous ring & rotating starlight rays", "Signature"),
        ClickAnimationOption("water_ripple", "Water Ripples", "3 smooth concentric liquid wave rings", "Calm"),
        ClickAnimationOption("confetti_pop", "Confetti Pop", "Colorful micro-confetti burst outward", "Playful"),
        ClickAnimationOption("star_bloom", "Star Bloom", "4-point glowing star flash with halo", "Bright"),
        ClickAnimationOption("heart_pulse", "Heart Float", "Delicate glowing heart rising softly", "Charm"),
        ClickAnimationOption("rupee_glow", "Coin Halo", "Radiant golden ring with orbiting glints", "Finance"),
        ClickAnimationOption("firework_nova", "Firework Nova", "12 fine starburst trails & embers", "Vibrant"),
        ClickAnimationOption("neon_pulse", "Neon Sonar", "Double crisp sonar rings with core glow", "Modern"),
        ClickAnimationOption("diamond_prism", "Diamond Prism", "Rotating expanding geometric diamonds", "Luxury"),
        ClickAnimationOption("petal_bloom", "Lotus Petals", "6 soft petals blooming gracefully", "Organic"),
        ClickAnimationOption("orbital_dots", "Orbit Swirl", "4 glowing orbs spiraling outward", "Dynamic"),
        ClickAnimationOption("prism_flare", "Prism Flare", "Sharp lens-flare cross rays & flash", "Sleek")
    )

    fun resolve(id: String): ClickAnimationOption =
        allAnimations.firstOrNull { it.id == id } ?: allAnimations.first()
}
