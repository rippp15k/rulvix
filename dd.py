def edit(p, old, new, count=1):
    s=open(p).read()
    assert s.count(old)==count,(p,old[:70],s.count(old))
    open(p,'w').write(s.replace(old,new))
p='SearchRanking.kt'
edit(p,'''private fun parseRecencyScore''','''private val EXTRA_TITLE_REGEX =
    Regex("\\\\b(world premiere|red carpet|premiere event|behind the scenes|making of|featurette|sneak peek|official trailer)\\\\b")
private val THE_MOVIE_REGEX = Regex("\\\\s+the movie(?=\\\\s|$)")
private val TRAILING_MOVIE_REGEX = Regex("(?<=\\\\S\\\\s\\\\S{1,40})\\\\s+movie(?=\\\\s+\\\\d+$|$)")

/** "Ejen Ali: The Movie", "Ejen Ali Movie" and "Ejen Ali Movie 1" share one base title. */
private fun baseTitle(title: String): String =
    normalizeSearchText(title)
        .replace(THE_MOVIE_REGEX, "")
        .replace(TRAILING_MOVIE_REGEX, "")
        .removeSuffix(" 1")
        .trim()

/**
 * Shows each title once. Repeated entries (same type, same base title, release year at most one apart,
 * or the same poster) collapse into the best one, at the position of the first. Extras such as a
 * "World Premiere" clip are hidden when the title itself is in the list, unless the query asks for them.
 */
internal fun collapseDuplicates(items: List<MediaItem>, query: String): List<MediaItem> {
    val wantsExtras = EXTRA_TITLE_REGEX.containsMatchIn(normalizeSearchText(query))
    val mainTitles = items
        .filterNot { EXTRA_TITLE_REGEX.containsMatchIn(normalizeSearchText(it.title)) }
        .map { baseTitle(it.title) }
        .filter { it.length >= 3 }

    fun quality(item: MediaItem): Int =
        (if (!item.posterUrl.isNullOrBlank()) 4 else 0) +
            (if ((item.rating?.toFloatOrNull() ?: 0f) > 0f) 2 else 0) +
            (if (item.year != null) 1 else 0)

    val kept = ArrayList<MediaItem>(items.size)
    for (item in items) {
        val normalized = normalizeSearchText(item.title)
        if (!wantsExtras && EXTRA_TITLE_REGEX.containsMatchIn(normalized) &&
            mainTitles.any { normalized.contains(it) }
        ) continue

        val base = baseTitle(item.title)
        val index = kept.indexOfFirst { other ->
            if (other.type != item.type) return@indexOfFirst false
            val samePoster = !item.posterUrl.isNullOrBlank() && item.posterUrl == other.posterUrl
            val a = item.year
            val b = other.year
            val sameName = base.isNotEmpty() && base == baseTitle(other.title) &&
                (a == null || b == null || kotlin.math.abs(a - b) <= 1)
            samePoster || sameName
        }
        if (index < 0) {
            kept.add(item)
        } else if (quality(item) > quality(kept[index])) {
            kept[index] = item
        }
    }
    return kept
}

private fun parseRecencyScore''')
edit(p,'''    if (normQuery.isBlank()) {
        return items.sortedWith(''','''    if (normQuery.isBlank()) {
        return collapseDuplicates(items, query).sortedWith(''')
edit(p,'''    return items.sortedWith(
        compareByDescending<MediaItem> { com.rulvix.ui.util.CatalogQuality.tier(it) }
            .thenByDescending { matchTier(it) }''','''    return collapseDuplicates(items, query).sortedWith(
        compareByDescending<MediaItem> { com.rulvix.ui.util.CatalogQuality.tier(it) }
            .thenByDescending { matchTier(it) }''')
# short words must match exactly, so "ejen" no longer finds "Ebenezer"
edit(p,"    len <= 3 -> 0\n","    len <= 4 -> 0\n")
edit('SearchScreen.kt','PosterRow(title = "Top Results", items = fallbackTop','PosterRow(title = "Popular Right Now", items = fallbackTop')
