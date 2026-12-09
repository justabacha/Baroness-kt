package com.baroness.app.data

import com.baroness.app.models.VibeQuote

object SignatureLoops {
    private const val BASE_URL = "https://pub-f2be0b8ca1034680b78c597ec12c2ad1.r2.dev/quotes"

    val quotes = listOf(
        VibeQuote(
            id = "vibe_00",
            part1 = "<lifesavers>you are special to me</>",
            part2 = "<lifesavers>let whoever think whatever</>",
            photo1 = "$BASE_URL/Image-79.jpg",
            photo2 = "$BASE_URL/Image-80.jpg"
        )
    )
}
