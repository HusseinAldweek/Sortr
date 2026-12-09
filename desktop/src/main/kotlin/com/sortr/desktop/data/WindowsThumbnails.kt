package com.sortr.desktop.data

import com.sun.jna.Function
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.WString
import com.sun.jna.platform.win32.GDI32
import com.sun.jna.platform.win32.Guid
import com.sun.jna.platform.win32.Ole32
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinGDI
import com.sun.jna.platform.win32.WinNT
import com.sun.jna.ptr.PointerByReference
import com.sun.jna.win32.StdCallLibrary
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.logging.Level
import java.util.logging.Logger

/**
 * Pictures Windows itself can draw for a file, as File Explorer shows them: frames of videos, and
 * HEIC photos (with Microsoft's HEIF extension, which Windows 11 usually has). Read through the
 * Shell's IShellItemImageFactory on a few threads of their own; nothing is written anywhere by
 * Sortr. Gives null when Windows has no picture for the file, or on other systems.
 */
object WindowsThumbnails {

    private val log = Logger.getLogger("WindowsThumbnails")
    private val isWindows = System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)

    @Suppress("FunctionName")
    private interface Shell : StdCallLibrary {
        fun SHCreateItemFromParsingName(path: WString, bindContext: Pointer?, riid: Guid.REFIID, item: PointerByReference): WinNT.HRESULT
    }

    private val shell: Shell? by lazy {
        if (!isWindows) return@lazy null
        runCatching { Native.load("shell32", Shell::class.java) }
            .onFailure { log.log(Level.WARNING, "No Windows thumbnails", it) }
            .getOrNull()
    }

    private val comReady = ThreadLocal.withInitial { false }

    /** COM wants each thread set up once; these threads live as long as Sortr. */
    private val threads: ExecutorService = Executors.newFixedThreadPool(THREADS) { task ->
        Thread(task, "windows-thumbnails").apply { isDaemon = true }
    }

    /** Whether Windows can be asked at all. */
    val available: Boolean get() = shell != null

    /** A picture of [file] at most [side] pixels on its long side, or null. */
    fun read(file: File, side: Int): BufferedImage? {
        if (shell == null || !file.isFile) return null
        return runCatching { threads.submit(Callable { readHere(file, side) }).get(TIMEOUT_S, TimeUnit.SECONDS) }
            .onFailure { if (it !is InterruptedException) log.log(Level.FINE, "No thumbnail for ${file.name}", it) }
            .getOrNull()
    }

    private fun readHere(file: File, side: Int): BufferedImage? {
        val shell = shell ?: return null
        if (!comReady.get()) {
            Ole32.INSTANCE.CoInitializeEx(null, Ole32.COINIT_APARTMENTTHREADED or Ole32.COINIT_DISABLE_OLE1DDE)
            comReady.set(true)
        }
        val itemRef = PointerByReference()
        val created = shell.SHCreateItemFromParsingName(WString(file.absolutePath), null, Guid.REFIID(IID_IMAGE_FACTORY), itemRef)
        if (created.toInt() != 0 || itemRef.value == null) return null
        val factory = itemRef.value
        try {
            val table = factory.getPointer(0)
            val getImage = Function.getFunction(table.getPointer(3L * Native.POINTER_SIZE))
            // SIZE { cx, cy } goes by value: on 64-bit Windows that's one 64-bit number.
            val size = (side.toLong() and 0xFFFFFFFFL) or (side.toLong() shl 32)
            val bitmapRef = PointerByReference()
            val result = getImage.invokeInt(arrayOf(factory, size, FLAGS, bitmapRef))
            if (result != 0 || bitmapRef.value == null) return null
            return toImage(WinDef.HBITMAP(bitmapRef.value))
        } finally {
            Function.getFunction(factory.getPointer(0).getPointer(2L * Native.POINTER_SIZE)).invokeInt(arrayOf(factory))
        }
    }

    /** Copies a Windows bitmap's pixels into a Java image, then frees the bitmap. */
    private fun toImage(bitmap: WinDef.HBITMAP): BufferedImage? {
        try {
            val info = WinGDI.BITMAP()
            if (GDI32.INSTANCE.GetObject(bitmap, info.size(), info.pointer) == 0) return null
            info.read()
            val width = info.bmWidth.toInt()
            val height = Math.abs(info.bmHeight.toInt())
            if (width <= 0 || height <= 0) return null
            val header = WinGDI.BITMAPINFO()
            header.bmiHeader.biWidth = width
            header.bmiHeader.biHeight = -height // rows top to bottom
            header.bmiHeader.biPlanes = 1
            header.bmiHeader.biBitCount = 32
            header.bmiHeader.biCompression = WinGDI.BI_RGB
            val pixels = Memory(width.toLong() * height * 4)
            val screen = User32.INSTANCE.GetDC(null)
            val lines = try {
                GDI32.INSTANCE.GetDIBits(screen, bitmap, 0, height, pixels, header, WinGDI.DIB_RGB_COLORS)
            } finally {
                User32.INSTANCE.ReleaseDC(null, screen)
            }
            if (lines == 0) return null
            // Blue, green, red, alpha bytes read as one little-endian number are 0xAARRGGBB.
            val argb = pixels.getIntArray(0, width * height)
            val hasAlpha = argb.any { (it ushr 24) != 0 }
            val image = BufferedImage(width, height, if (hasAlpha) BufferedImage.TYPE_INT_ARGB_PRE else BufferedImage.TYPE_INT_RGB)
            image.setRGB(0, 0, width, height, argb, 0, width)
            return image
        } finally {
            GDI32.INSTANCE.DeleteObject(bitmap)
        }
    }

    private const val THREADS = 3
    private const val TIMEOUT_S = 20L

    /** SIIGBF_BIGGERSIZEOK | SIIGBF_THUMBNAILONLY: a real picture or nothing, never a file-type icon. */
    private const val FLAGS = 0x1 or 0x8

    private val IID_IMAGE_FACTORY = Guid.IID("{BCC18B79-BA16-442F-80C4-8A59C30C463B}")
}
