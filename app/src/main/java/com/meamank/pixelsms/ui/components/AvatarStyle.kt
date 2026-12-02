package com.meamank.pixelsms.ui.components

/** How an avatar is rendered for a given sender and settings state. */
enum class AvatarStyle {
    /** The saved contact's photo thumbnail. */
    PHOTO,

    /** A logo image bundled in the APK's assets, keyed by curated brand. */
    BUNDLED,

    /** Curated brand tile: brand color + monogram from the bundled brand table. */
    BRAND,

    /** Monogram tile with a category glyph for directory-known senders. */
    BRAND_MARK,

    /** Plain initial-on-tonal-color avatar. */
    PLAIN,
}

/** Small category glyph shown on a [SenderBrandMark]. */
enum class BrandGlyph {
    BANK,
    CARD,
    WALLET,
    CART,
    DELIVERY,
    GOVERNMENT,
    TELECOM,
    UTILITY,
    INVESTMENT,
    HEALTH,
    TRAVEL,
    NONE,
}

/**
 * Picks the avatar rendering. With rich avatars ON the fallback chain is:
 * contact photo → bundled asset logo → curated brand tile → category glyph
 * tile (directory-known sender) → plain letter avatar. OFF is always plain -
 * no photos, no logos, no brand colors. Unknown senders always land on the
 * letter avatar, never a blank tile.
 */
fun avatarStyleFor(
    richAvatars: Boolean,
    photoUri: String?,
    isKnownSender: Boolean,
    hasBundledLogo: Boolean = false,
    hasBrand: Boolean = false,
): AvatarStyle =
    when {
        !richAvatars -> AvatarStyle.PLAIN
        photoUri != null -> AvatarStyle.PHOTO
        hasBundledLogo -> AvatarStyle.BUNDLED
        hasBrand -> AvatarStyle.BRAND
        isKnownSender -> AvatarStyle.BRAND_MARK
        else -> AvatarStyle.PLAIN
    }

/** Maps a curated brand's category to its badge glyph. */
fun BrandCategory.toGlyph(): BrandGlyph =
    when (this) {
        BrandCategory.BANK -> BrandGlyph.BANK
        BrandCategory.CARD -> BrandGlyph.CARD
        BrandCategory.WALLET -> BrandGlyph.WALLET
        BrandCategory.TELECOM -> BrandGlyph.TELECOM
        BrandCategory.ECOMMERCE -> BrandGlyph.CART
        BrandCategory.DELIVERY -> BrandGlyph.DELIVERY
        BrandCategory.GOVERNMENT -> BrandGlyph.GOVERNMENT
        BrandCategory.UTILITY -> BrandGlyph.UTILITY
        BrandCategory.INVESTMENT -> BrandGlyph.INVESTMENT
        BrandCategory.HEALTH -> BrandGlyph.HEALTH
        BrandCategory.TRAVEL -> BrandGlyph.TRAVEL
        BrandCategory.OTHER -> BrandGlyph.NONE
    }

/**
 * The badge glyph an avatar renders, independent of the rich-avatars
 * setting: the category glyph is informational (bank / wallet / telecom /
 * government…), not decoration, so it stays visible on the plain letter
 * avatar too. A curated brand's category wins when it maps to a real glyph;
 * otherwise the message-derived [glyph] is used.
 */
fun avatarBadgeGlyph(
    brandCategory: BrandCategory?,
    glyph: BrandGlyph,
): BrandGlyph = brandCategory?.toGlyph()?.takeIf { it != BrandGlyph.NONE } ?: glyph

