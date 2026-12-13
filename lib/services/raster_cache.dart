import 'dart:convert';
import 'dart:ui' as ui;

import '../models/animation.dart';

/// Decoded raster images used by [ImageElement]s, keyed by their PNG payload.
///
/// Decoding is asynchronous while painting is synchronous, so images are
/// decoded ahead of time and the painter simply skips ones that are not ready
/// yet (they appear on the next frame).
abstract final class RasterCache {
  static final Map<String, ui.Image> _images = <String, ui.Image>{};

  static ui.Image? get(String pngBase64) => _images[pngBase64];

  static Future<ui.Image?> preload(String pngBase64) async {
    final ui.Image? existing = _images[pngBase64];
    if (existing != null) {
      return existing;
    }
    try {
      final ui.Codec codec =
          await ui.instantiateImageCodec(base64Decode(pngBase64));
      final ui.FrameInfo frame = await codec.getNextFrame();
      _images[pngBase64] = frame.image;
      return frame.image;
    } catch (_) {
      return null;
    }
  }

  static Future<void> preloadProject(AnimationProject project) async {
    for (final Frame frame in project.frames) {
      for (final List<DrawElement> elements in frame.content.values) {
        for (final DrawElement element in elements) {
          if (element is ImageElement) {
            await preload(element.pngBase64);
          }
        }
      }
    }
  }

  static void clear() {
    for (final ui.Image image in _images.values) {
      image.dispose();
    }
    _images.clear();
  }
}
