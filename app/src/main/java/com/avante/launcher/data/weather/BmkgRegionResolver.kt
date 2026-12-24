package com.avante.launcher.data.weather

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class BmkgRegion(
    val adm4: String,
    val name: String,
    val lat: Double,
    val lon: Double
)

/**
 * Offline Haversine nearest-centroid lookup mapping Indonesian GPS coordinates
 * to verified Kemendagri level-IV (kelurahan/desa) adm4 region codes for BMKG.
 */
object BmkgRegionResolver {

    private const val MIN_INDONESIA_LAT = -11.5
    private const val MAX_INDONESIA_LAT = 6.5
    private const val MIN_INDONESIA_LON = 94.5
    private const val MAX_INDONESIA_LON = 141.5
    private const val EARTH_RADIUS_KM = 6371.0

    val regions: List<BmkgRegion> = listOf(
        // Jabodetabek & Banten
        BmkgRegion("32.01.20.2006", "Parung Panjang", -6.3450, 106.5650),
        BmkgRegion("36.03.23.1001", "Cisauk / BSD", -6.3220, 106.6410),
        BmkgRegion("36.74.01.1001", "Serpong", -6.3170, 106.6660),
        BmkgRegion("36.74.02.1001", "Serpong Utara", -6.2450, 106.6520),
        BmkgRegion("36.74.03.1001", "Pondok Aren", -6.2650, 106.7050),
        BmkgRegion("36.74.04.1001", "Ciputat", -6.3010, 106.7560),
        BmkgRegion("36.74.06.1001", "Pamulang", -6.3430, 106.7370),
        BmkgRegion("36.71.01.1001", "Tangerang", -6.1783, 106.6319),
        BmkgRegion("36.71.07.1001", "Karawaci", -6.2020, 106.6090),
        BmkgRegion("32.01.01.1001", "Cibinong", -6.4816, 106.8540),
        BmkgRegion("32.71.03.1001", "Bogor", -6.5971, 106.8060),
        BmkgRegion("32.76.01.1001", "Depok", -6.4025, 106.7942),
        BmkgRegion("32.75.01.1001", "Bekasi", -6.2383, 106.9756),
        BmkgRegion("32.16.09.2001", "Cikarang", -6.2615, 107.1528),
        BmkgRegion("31.71.01.1001", "Jakarta Pusat", -6.1754, 106.8272),
        BmkgRegion("31.72.01.1001", "Jakarta Utara", -6.1384, 106.8639),
        BmkgRegion("31.73.01.1001", "Jakarta Barat", -6.1674, 106.7637),
        BmkgRegion("31.74.01.1001", "Jakarta Selatan", -6.2615, 106.8106),
        BmkgRegion("31.75.01.1001", "Jakarta Timur", -6.2250, 106.9004),
        BmkgRegion("36.73.01.1001", "Serang", -6.1104, 106.1640),
        BmkgRegion("36.72.01.1001", "Cilegon", -6.0025, 106.0112),

        // Major Indonesian cities
        BmkgRegion("32.73.02.1005", "Bandung", -6.9175, 107.6191),
        BmkgRegion("32.74.01.1001", "Cirebon", -6.7320, 108.5523),
        BmkgRegion("33.74.01.1001", "Semarang", -6.9667, 110.4167),
        BmkgRegion("34.71.01.1001", "Yogyakarta", -7.7956, 110.3695),
        BmkgRegion("33.72.01.1001", "Solo", -7.5755, 110.8243),
        BmkgRegion("35.78.01.1001", "Surabaya", -7.2575, 112.7521),
        BmkgRegion("35.73.01.1001", "Malang", -7.9666, 112.6326),
        BmkgRegion("51.71.01.1001", "Denpasar", -8.6705, 115.2126),
        BmkgRegion("12.71.01.1001", "Medan", 3.5952, 98.6722),
        BmkgRegion("16.71.01.1001", "Palembang", -2.9761, 104.7754),
        BmkgRegion("18.71.01.1001", "Bandar Lampung", -5.4292, 105.2610),
        BmkgRegion("13.71.01.1001", "Padang", -0.9471, 100.4172),
        BmkgRegion("14.71.01.1001", "Pekanbaru", 0.5071, 101.4478),
        BmkgRegion("21.71.01.1001", "Batam", 1.0456, 104.0305),
        BmkgRegion("64.71.01.1001", "Balikpapan", -1.2379, 116.8529),
        BmkgRegion("64.72.01.1001", "Samarinda", -0.5022, 117.1536),
        BmkgRegion("63.71.01.1001", "Banjarmasin", -3.3194, 114.5908),
        BmkgRegion("61.71.01.1001", "Pontianak", -0.0263, 109.3425),
        BmkgRegion("73.71.01.1001", "Makassar", -5.1477, 119.4327),
        BmkgRegion("71.71.01.1001", "Manado", 1.4748, 124.8421),
        BmkgRegion("52.71.01.1001", "Mataram", -8.5833, 116.1167),
        BmkgRegion("53.71.01.1001", "Kupang", -10.1772, 123.6070),
        BmkgRegion("81.71.01.1001", "Ambon", -3.6954, 128.1814),
        BmkgRegion("91.71.01.1001", "Jayapura", -2.5916, 140.6690)
    )

    fun isInIndonesia(lat: Double, lon: Double): Boolean {
        if (!lat.isFinite() || !lon.isFinite()) return false
        return lat in MIN_INDONESIA_LAT..MAX_INDONESIA_LAT &&
            lon in MIN_INDONESIA_LON..MAX_INDONESIA_LON
    }

    fun resolveEntry(lat: Double, lon: Double): BmkgRegion? {
        if (!isInIndonesia(lat, lon)) return null
        return regions.minByOrNull { region ->
            haversineKm(lat, lon, region.lat, region.lon)
        }
    }

    fun resolveAdm4(lat: Double, lon: Double): String? {
        return resolveEntry(lat, lon)?.adm4
    }

    internal fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)

        val sinLat = sin(dLat / 2.0)
        val sinLon = sin(dLon / 2.0)
        val a = sinLat * sinLat + cos(rLat1) * cos(rLat2) * sinLon * sinLon
        val c = 2.0 * asin(sqrt(a.coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_KM * c
    }
}
