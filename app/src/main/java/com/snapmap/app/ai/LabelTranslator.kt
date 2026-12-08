package com.snapmap.app.ai

import java.util.Locale

/**
 * Terjemahan label ML Kit (bahasa Inggris) ke Bahasa Indonesia.
 * Label yang tidak ada di kamus tetap dipakai dalam bahasa Inggris (huruf kecil).
 */
object LabelTranslator {
    private val dictionary = mapOf(
        "building" to "bangunan", "sky" to "langit", "cloud" to "awan", "tree" to "pohon",
        "plant" to "tanaman", "flower" to "bunga", "food" to "makanan", "dish" to "hidangan",
        "cuisine" to "kuliner", "drink" to "minuman", "coffee" to "kopi", "tableware" to "peralatan makan",
        "person" to "orang", "people" to "orang-orang", "crowd" to "keramaian", "smile" to "senyum",
        "selfie" to "swafoto", "car" to "mobil", "vehicle" to "kendaraan", "bicycle" to "sepeda",
        "motorcycle" to "motor", "road" to "jalan", "street" to "jalan raya", "bridge" to "jembatan",
        "river" to "sungai", "lake" to "danau", "sea" to "laut", "beach" to "pantai", "water" to "air",
        "mountain" to "gunung", "sunset" to "matahari terbenam", "night" to "malam", "city" to "kota",
        "tower" to "menara", "monument" to "monumen", "statue" to "patung", "temple" to "kuil",
        "mosque" to "masjid", "church" to "gereja", "museum" to "museum", "park" to "taman",
        "garden" to "kebun", "grass" to "rumput", "animal" to "hewan", "dog" to "anjing", "cat" to "kucing",
        "bird" to "burung", "fish" to "ikan", "market" to "pasar", "shop" to "toko", "room" to "ruangan",
        "window" to "jendela", "door" to "pintu", "wall" to "dinding", "roof" to "atap", "stairs" to "tangga",
        "art" to "seni", "painting" to "lukisan", "musical instrument" to "alat musik", "book" to "buku",
        "toy" to "mainan", "clothing" to "pakaian", "hat" to "topi", "shoe" to "sepatu", "bag" to "tas",
        "lighting" to "pencahayaan", "fun" to "seru", "leisure" to "rekreasi", "vacation" to "liburan",
        "boat" to "perahu", "ship" to "kapal", "train" to "kereta", "airplane" to "pesawat",
        "skyscraper" to "gedung pencakar langit", "house" to "rumah", "flag" to "bendera",
        "fountain" to "air mancur", "pier" to "dermaga", "sand" to "pasir", "rock" to "batu",
        "forest" to "hutan", "fruit" to "buah", "vegetable" to "sayur", "bread" to "roti",
        "noodle" to "mi", "rice" to "nasi", "dessert" to "makanan penutup", "pizza" to "pizza",
        "glasses" to "kacamata", "jacket" to "jaket", "team" to "tim", "event" to "acara",
        "concert" to "konser", "stadium" to "stadion", "sports" to "olahraga", "hand" to "tangan",
        "eyelash" to "bulu mata", "metal" to "logam", "wood" to "kayu", "pattern" to "pola",
        "screenshot" to "tangkapan layar", "poster" to "poster", "net" to "jaring", "bench" to "bangku",
        "umbrella" to "payung", "cool" to "keren", "superhero" to "superhero", "pet" to "hewan peliharaan",
    )

    val size: Int get() = dictionary.size

    fun translate(label: String): String {
        val key = label.trim().lowercase(Locale.ROOT)
        return dictionary[key] ?: key
    }
}
