package com.quearn.ads

/** Banner sizes, in dp. They match the sizes you can pick for a banner unit in your publisher account. */
enum class QuearnAdSize(val width: Int, val height: Int) {
    SIZE_320_50(320, 50),
    SIZE_320_100(320, 100),
    SIZE_300_250(300, 250),
    SIZE_728_90(728, 90),
    SIZE_300_600(300, 600),
    SIZE_970_250(970, 250),

    /** The full width of the banner's container, with a height that suits it (50 to 90 dp). */
    ADAPTIVE(0, 0);

    /** The size as the serve endpoint names it ("320x50"); null for adaptive banners, which send width and height. */
    internal val wire: String?
        get() = if (this == ADAPTIVE) null else "${width}x$height"

    internal companion object {
        /** The value of `app:quearnAdSize` in layout XML (same order as the constants). */
        fun fromXml(value: Int): QuearnAdSize = QuearnAdSize.entries.getOrElse(value) { QuearnAdSize.SIZE_320_50 }
    }
}
