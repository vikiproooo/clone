package com.clone.app

/**
 * JNI entry points implemented in C++ (see app/src/main/cpp).
 */
object NativeBridge {
    init {
        System.loadLibrary("clone")
    }

    external fun version(): String

    /** Flood fill in place on an ARGB pixel buffer, returns the number of pixels changed. */
    external fun floodFill(
        pixels: IntArray,
        width: Int,
        height: Int,
        startX: Int,
        startY: Int,
        fillColor: Int,
        tolerance: Int,
    ): Int
}
