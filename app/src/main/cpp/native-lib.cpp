#include <jni.h>

#include <cstdint>
#include <cstdlib>
#include <string>
#include <vector>

namespace {

inline int channel(int color, int shift) {
    return (color >> shift) & 0xFF;
}

inline bool matches(int a, int b, int tolerance) {
    return std::abs(channel(a, 0) - channel(b, 0)) <= tolerance &&
           std::abs(channel(a, 8) - channel(b, 8)) <= tolerance &&
           std::abs(channel(a, 16) - channel(b, 16)) <= tolerance &&
           std::abs(channel(a, 24) - channel(b, 24)) <= tolerance;
}

}  // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_clone_app_NativeBridge_version(JNIEnv *env, jobject /* this */) {
    return env->NewStringUTF("Clone native 0.1");
}

extern "C" JNIEXPORT jint JNICALL
Java_com_clone_app_NativeBridge_floodFill(
    JNIEnv *env,
    jobject /* this */,
    jintArray pixelsArray,
    jint width,
    jint height,
    jint startX,
    jint startY,
    jint fillColor,
    jint tolerance) {
    if (pixelsArray == nullptr || width <= 0 || height <= 0) {
        return 0;
    }
    if (startX < 0 || startY < 0 || startX >= width || startY >= height) {
        return 0;
    }

    jint *pixels = env->GetIntArrayElements(pixelsArray, nullptr);
    if (pixels == nullptr) {
        return 0;
    }

    const int target = pixels[startY * width + startX];
    if (target == fillColor) {
        env->ReleaseIntArrayElements(pixelsArray, pixels, JNI_ABORT);
        return 0;
    }

    std::vector<uint8_t> visited(static_cast<size_t>(width) * height, 0);
    std::vector<int> stack;
    stack.push_back(startY * width + startX);
    int changed = 0;

    while (!stack.empty()) {
        const int position = stack.back();
        stack.pop_back();
        if (visited[position]) {
            continue;
        }
        const int row = position / width;
        int left = position % width;
        int right = left;

        while (left > 0 && !visited[row * width + left - 1] &&
               matches(pixels[row * width + left - 1], target, tolerance)) {
            --left;
        }
        while (right < width - 1 && !visited[row * width + right + 1] &&
               matches(pixels[row * width + right + 1], target, tolerance)) {
            ++right;
        }

        for (int column = left; column <= right; ++column) {
            const int index = row * width + column;
            if (visited[index]) {
                continue;
            }
            visited[index] = 1;
            pixels[index] = fillColor;
            ++changed;

            if (row > 0) {
                const int up = (row - 1) * width + column;
                if (!visited[up] && matches(pixels[up], target, tolerance)) {
                    stack.push_back(up);
                }
            }
            if (row < height - 1) {
                const int down = (row + 1) * width + column;
                if (!visited[down] && matches(pixels[down], target, tolerance)) {
                    stack.push_back(down);
                }
            }
        }
    }

    env->ReleaseIntArrayElements(pixelsArray, pixels, 0);
    return changed;
}
