package app.tossit.crop

enum class OutFormat { JPEG, PNG, WEBP }

/** Nom, type et format de la version rognée. */
data class CropOutput(val displayName: String, val mimeType: String, val format: OutFormat)

/**
 * Même nom et même format que l'original quand Android sait l'écrire (JPEG, PNG, WebP) ;
 * sinon (HEIC…) JPEG, avec l'extension changée en `.jpg`.
 */
fun cropOutput(name: String, mimeType: String): CropOutput = when (mimeType.lowercase()) {
    "image/jpeg" -> CropOutput(name, "image/jpeg", OutFormat.JPEG)
    "image/png" -> CropOutput(name, "image/png", OutFormat.PNG)
    "image/webp" -> CropOutput(name, "image/webp", OutFormat.WEBP)
    else -> CropOutput(name.substringBeforeLast('.') + ".jpg", "image/jpeg", OutFormat.JPEG)
}

/** Opérations réelles (MediaStore, fichiers) ; un faux les remplace dans les tests. */
interface CropStore<T> {
    suspend fun canWriteIn(item: T): Boolean
    suspend fun trash(item: T): Boolean
    suspend fun untrash(item: T): Boolean

    /** Écrit la version rognée à la place de l'original (même dossier) ; null en cas d'échec. */
    suspend fun write(original: T, bytes: ByteArray, out: CropOutput): T?
}

sealed interface CropResult<out T> {
    data class Done<T>(val crop: T) : CropResult<T>
    data object NotAllowed : CropResult<Nothing>
    data object Failed : CropResult<Nothing>
}

/**
 * Remplace [item] par sa version rognée, dans un ordre qui ne perd jamais l'original : on vérifie qu'on pourra
 * écrire, on prépare les octets, puis seulement l'original part à la corbeille ; si l'écriture échoue ensuite,
 * il en ressort aussitôt.
 */
suspend fun <T> replaceWithCrop(store: CropStore<T>, item: T, out: CropOutput, encode: suspend () -> ByteArray?): CropResult<T> {
    if (!store.canWriteIn(item)) return CropResult.NotAllowed
    val bytes = encode() ?: return CropResult.Failed
    if (!store.trash(item)) return CropResult.Failed
    val crop = store.write(item, bytes, out)
    if (crop == null) {
        store.untrash(item)
        return CropResult.Failed
    }
    return CropResult.Done(crop)
}
