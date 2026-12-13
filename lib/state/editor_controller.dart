import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';
import 'dart:ui';

import 'package:flutter/foundation.dart';

import '../models/animation.dart';
import '../services/raster_cache.dart';
import '../services/renderer.dart';

/// Editing state for a single animation project.
///
/// Owns the mutable project, the current frame/layer selection, the active
/// tool settings, playback and a snapshot based undo/redo history.
class EditorController extends ChangeNotifier {
  EditorController(this._project) {
    _ensureSelections();
  }

  AnimationProject _project;
  int _frameIndex = 0;
  int _layerIndex = 0;

  DrawTool _tool = DrawTool.brush;
  Color _color = const Color(0xFF1B1B1F);
  double _brushSize = 10;
  double _brushOpacity = 1;
  bool _pressure = true;
  bool _smoothing = true;
  bool _mirror = false;
  bool _grid = false;
  ShapeKind _shapeKind = ShapeKind.line;
  bool _shapeFilled = false;

  bool _onionSkin = false;
  int _onionBefore = 1;
  int _onionAfter = 1;
  double _onionOpacity = 0.35;

  bool _playing = false;
  Timer? _playTimer;
  int _playTick = 0;

  bool _dirty = false;

  final List<String> _undoStack = <String>[];
  final List<String> _redoStack = <String>[];
  static const int _maxHistory = 35;

  // ---------------------------------------------------------------------
  // Project & selection
  // ---------------------------------------------------------------------

  AnimationProject get project => _project;
  Frame get currentFrame => _project.frames[_frameIndex];
  LayerInfo get currentLayer => _project.layers[_layerIndex];
  int get frameIndex => _frameIndex;
  int get layerIndex => _layerIndex;
  bool get dirty => _dirty;

  List<DrawElement> get currentElements =>
      currentFrame.elementsFor(currentLayer.id);

  void markSaved() {
    _dirty = false;
  }

  void _ensureSelections() {
    _frameIndex = _frameIndex.clamp(0, _project.frames.length - 1).toInt();
    _layerIndex = _layerIndex.clamp(0, _project.layers.length - 1).toInt();
  }

  void selectFrame(int index) {
    if (index < 0 || index >= _project.frames.length) {
      return;
    }
    _frameIndex = index;
    _playTick = 0;
    notifyListeners();
  }

  void selectLayer(int index) {
    if (index < 0 || index >= _project.layers.length) {
      return;
    }
    _layerIndex = index;
    notifyListeners();
  }

  void _markChanged() {
    _dirty = true;
    _project.updatedAt = DateTime.now();
    notifyListeners();
  }

  // ---------------------------------------------------------------------
  // Tool settings
  // ---------------------------------------------------------------------

  DrawTool get tool => _tool;
  Color get color => _color;
  double get brushSize => _brushSize;
  double get brushOpacity => _brushOpacity;
  bool get pressureEnabled => _pressure;
  bool get smoothingEnabled => _smoothing;
  bool get mirrorEnabled => _mirror;
  bool get gridEnabled => _grid;
  ShapeKind get shapeKind => _shapeKind;
  bool get shapeFilled => _shapeFilled;
  bool get onionSkinEnabled => _onionSkin;
  int get onionBefore => _onionBefore;
  int get onionAfter => _onionAfter;
  double get onionOpacity => _onionOpacity;
  bool get isPlaying => _playing;

  void setTool(DrawTool tool) {
    _tool = tool;
    notifyListeners();
  }

  void setColor(Color color) {
    _color = color;
    notifyListeners();
  }

  void setBrushSize(double size) {
    _brushSize = size.clamp(0.5, 400).toDouble();
    notifyListeners();
  }

  void setBrushOpacity(double opacity) {
    _brushOpacity = opacity.clamp(0.01, 1).toDouble();
    notifyListeners();
  }

  void togglePressure() {
    _pressure = !_pressure;
    notifyListeners();
  }

  void toggleSmoothing() {
    _smoothing = !_smoothing;
    notifyListeners();
  }

  void toggleMirror() {
    _mirror = !_mirror;
    notifyListeners();
  }

  void toggleGrid() {
    _grid = !_grid;
    notifyListeners();
  }

  void setShapeKind(ShapeKind kind) {
    _shapeKind = kind;
    notifyListeners();
  }

  void toggleShapeFilled() {
    _shapeFilled = !_shapeFilled;
    notifyListeners();
  }

  void toggleOnionSkin() {
    _onionSkin = !_onionSkin;
    notifyListeners();
  }

  void setOnionBefore(int value) {
    _onionBefore = value.clamp(0, 5).toInt();
    notifyListeners();
  }

  void setOnionAfter(int value) {
    _onionAfter = value.clamp(0, 5).toInt();
    notifyListeners();
  }

  void setOnionOpacity(double value) {
    _onionOpacity = value.clamp(0.05, 1).toDouble();
    notifyListeners();
  }

  void setFps(double fps) {
    _project.fps = fps.clamp(1, 60).toDouble();
    if (_playing) {
      _restartPlaybackTimer();
    }
    _markChanged();
  }

  void setBackground(Color color) {
    _project.background = color;
    _markChanged();
  }

  void renameProject(String name) {
    final String trimmed = name.trim();
    if (trimmed.isEmpty) {
      return;
    }
    _project.name = trimmed;
    _markChanged();
  }

  // ---------------------------------------------------------------------
  // Drawing
  // ---------------------------------------------------------------------

  void addElement(DrawElement element) {
    addElements(<DrawElement>[element]);
  }

  void addElements(List<DrawElement> elements) {
    if (elements.isEmpty || currentLayer.locked) {
      return;
    }
    _pushUndo();
    currentFrame.content
        .putIfAbsent(currentLayer.id, () => <DrawElement>[])
        .addAll(elements);
    _markChanged();
  }

  void removeElementAt(int index) {
    final List<DrawElement> elements = currentFrame.content[currentLayer.id] ??
        <DrawElement>[];
    if (index < 0 || index >= elements.length || currentLayer.locked) {
      return;
    }
    _pushUndo();
    elements.removeAt(index);
    _markChanged();
  }

  void clearLayer() {
    if (currentLayer.locked) {
      return;
    }
    _pushUndo();
    currentFrame.content[currentLayer.id] = <DrawElement>[];
    _markChanged();
  }

  void replaceLayerElements(List<DrawElement> elements) {
    _pushUndo();
    currentFrame.content[currentLayer.id] = elements;
    _markChanged();
  }

  // ---------------------------------------------------------------------
  // Raster tools (fill, eyedropper)
  // ---------------------------------------------------------------------

  Future<Image> _renderLayerImage(
    AnimationProject project,
    List<DrawElement> elements,
  ) async {
    final PictureRecorder recorder = PictureRecorder();
    final Canvas canvas = Canvas(recorder);
    final Size size =
        Size(project.width.toDouble(), project.height.toDouble());
    canvas.saveLayer(Offset.zero & size, Paint());
    for (final DrawElement element in elements) {
      paintElement(canvas, element);
    }
    canvas.restore();
    final Picture picture = recorder.endRecording();
    try {
      return await picture.toImage(project.width, project.height);
    } finally {
      picture.dispose();
    }
  }

  Future<Image> _imageFromPixels(
    Uint8List pixels,
    int width,
    int height,
  ) {
    final Completer<Image> completer = Completer<Image>();
    decodeImageFromPixels(
      pixels,
      width,
      height,
      PixelFormat.rgba8888,
      completer.complete,
    );
    return completer.future;
  }

  /// Paint-bucket fill starting at [point] on the current layer.
  Future<void> fillAt(Offset point, {double tolerance = 0.12}) async {
    if (currentLayer.locked) {
      return;
    }
    final AnimationProject project = _project;
    final List<DrawElement> elements = currentElements;
    final Image image = await _renderLayerImage(project, elements);
    final ByteData? data =
        await image.toByteData(format: ImageByteFormat.rawRgba);
    final int width = image.width;
    final int height = image.height;
    image.dispose();
    if (data == null) {
      return;
    }
    final Uint8List pixels = Uint8List.fromList(data.buffer.asUint8List());
    final int x = point.dx.round().clamp(0, width - 1).toInt();
    final int y = point.dy.round().clamp(0, height - 1).toInt();
    final int start = (y * width + x) * 4;
    final int targetR = pixels[start];
    final int targetG = pixels[start + 1];
    final int targetB = pixels[start + 2];
    final int targetA = pixels[start + 3];

    final int argb = _color.toARGB32();
    final int fillR = (argb >> 16) & 0xFF;
    final int fillG = (argb >> 8) & 0xFF;
    final int fillB = argb & 0xFF;
    final int fillA =
        (((argb >> 24) & 0xFF) * _brushOpacity).round().clamp(0, 255).toInt();

    if (targetR == fillR &&
        targetG == fillG &&
        targetB == fillB &&
        targetA == fillA) {
      return;
    }

    final double maxDistance = tolerance * 255;
    bool matches(int index) {
      final int offset = index * 4;
      final int dr = (pixels[offset] - targetR).abs();
      final int dg = (pixels[offset + 1] - targetG).abs();
      final int db = (pixels[offset + 2] - targetB).abs();
      final int da = (pixels[offset + 3] - targetA).abs();
      return dr <= maxDistance &&
          dg <= maxDistance &&
          db <= maxDistance &&
          da <= maxDistance;
    }

    final Uint8List visited = Uint8List(width * height);
    final List<int> stack = <int>[y * width + x];
    int changed = 0;
    while (stack.isNotEmpty) {
      final int position = stack.removeLast();
      if (visited[position] != 0) {
        continue;
      }
      final int row = position ~/ width;
      int left = position % width;
      int right = left;
      while (left > 0 &&
          visited[row * width + left - 1] == 0 &&
          matches(row * width + left - 1)) {
        left--;
      }
      while (right < width - 1 &&
          visited[row * width + right + 1] == 0 &&
          matches(row * width + right + 1)) {
        right++;
      }
      for (int column = left; column <= right; column++) {
        final int index = row * width + column;
        if (visited[index] != 0) {
          continue;
        }
        visited[index] = 1;
        final int offset = index * 4;
        pixels[offset] = fillR;
        pixels[offset + 1] = fillG;
        pixels[offset + 2] = fillB;
        pixels[offset + 3] = fillA;
        changed++;
        if (row > 0) {
          final int up = (row - 1) * width + column;
          if (visited[up] == 0 && matches(up)) {
            stack.add(up);
          }
        }
        if (row < height - 1) {
          final int down = (row + 1) * width + column;
          if (visited[down] == 0 && matches(down)) {
            stack.add(down);
          }
        }
      }
    }

    if (changed == 0) {
      return;
    }
    final Image filled = await _imageFromPixels(pixels, width, height);
    final ByteData? png =
        await filled.toByteData(format: ImageByteFormat.png);
    filled.dispose();
    if (png == null) {
      return;
    }
    final String encoded = base64Encode(png.buffer.asUint8List());
    addElement(
      ImageElement(
        id: newId(),
        pngBase64: encoded,
        bounds: Rect.fromLTWH(
          0,
          0,
          width.toDouble(),
          height.toDouble(),
        ),
      ),
    );
    await RasterCache.preload(encoded);
    notifyListeners();
  }

  /// Picks the colour under [point] from the composited frame.
  Future<void> pickColorAt(Offset point) async {
    final Image image = await renderFrameImage(
      _project,
      currentFrame,
      withBackground: true,
    );
    final ByteData? data =
        await image.toByteData(format: ImageByteFormat.rawRgba);
    final int width = image.width;
    final int height = image.height;
    image.dispose();
    if (data == null) {
      return;
    }
    final Uint8List pixels = Uint8List.fromList(data.buffer.asUint8List());
    final int x = point.dx.round().clamp(0, width - 1).toInt();
    final int y = point.dy.round().clamp(0, height - 1).toInt();
    final int offset = (y * width + x) * 4;
    final int argb = (pixels[offset + 3] << 24) |
        (pixels[offset] << 16) |
        (pixels[offset + 1] << 8) |
        pixels[offset + 2];
    _color = Color(argb);
    _tool = DrawTool.brush;
    notifyListeners();
  }

  // ---------------------------------------------------------------------
  // Frames
  // ---------------------------------------------------------------------

  void addFrame({bool duplicate = false}) {
    _pushUndo();
    final Frame source = currentFrame;
    final Frame frame = Frame(id: _newId(), hold: duplicate ? source.hold : 1);
    for (final LayerInfo layer in _project.layers) {
      final List<DrawElement> elements = source.elementsFor(layer.id);
      frame.content[layer.id] = duplicate
          ? List<DrawElement>.of(elements)
          : <DrawElement>[];
    }
    _project.frames.insert(_frameIndex + 1, frame);
    _frameIndex++;
    _markChanged();
  }

  void deleteFrame() {
    if (_project.frames.length == 1) {
      return;
    }
    _pushUndo();
    _project.frames.removeAt(_frameIndex);
    _ensureSelections();
    _markChanged();
  }

  void moveFrame(int from, int to) {
    if (from == to ||
        from < 0 ||
        to < 0 ||
        from >= _project.frames.length ||
        to >= _project.frames.length) {
      return;
    }
    _pushUndo();
    final Frame frame = _project.frames.removeAt(from);
    _project.frames.insert(to, frame);
    _frameIndex = to;
    _markChanged();
  }

  void setFrameHold(int hold) {
    _pushUndo();
    currentFrame.hold = hold.clamp(1, 120).toInt();
    _markChanged();
  }

  void copyFrame() {
    final Frame frame = currentFrame;
    _clipboard = <String, List<DrawElement>>{
      for (final MapEntry<String, List<DrawElement>> entry
          in frame.content.entries)
        entry.key: List<DrawElement>.of(entry.value),
    };
  }

  void pasteFrame() {
    if (_clipboard == null) {
      return;
    }
    _pushUndo();
    for (final MapEntry<String, List<DrawElement>> entry
        in _clipboard!.entries) {
      if (_project.layers.any((LayerInfo layer) => layer.id == entry.key)) {
        currentFrame.content[entry.key] = List<DrawElement>.of(entry.value);
      }
    }
    _markChanged();
  }

  Map<String, List<DrawElement>>? _clipboard;

  // ---------------------------------------------------------------------
  // Layers
  // ---------------------------------------------------------------------

  void addLayer() {
    _pushUndo();
    final LayerInfo layer = LayerInfo(
      id: _newId(),
      name: 'Layer ${_project.layers.length + 1}',
    );
    _project.layers.insert(_layerIndex, layer);
    for (final Frame frame in _project.frames) {
      frame.content[layer.id] = <DrawElement>[];
    }
    _ensureSelections();
    _markChanged();
  }

  void duplicateLayer() {
    _pushUndo();
    final LayerInfo source = currentLayer;
    final LayerInfo copy = LayerInfo(
      id: _newId(),
      name: '${source.name} copy',
      opacity: source.opacity,
      blendMode: source.blendMode,
    );
    _project.layers.insert(_layerIndex, copy);
    for (final Frame frame in _project.frames) {
      frame.content[copy.id] = List<DrawElement>.of(
        frame.elementsFor(source.id),
      );
    }
    _ensureSelections();
    _markChanged();
  }

  void deleteLayer() {
    if (_project.layers.length == 1) {
      return;
    }
    _pushUndo();
    final String id = currentLayer.id;
    _project.layers.removeAt(_layerIndex);
    for (final Frame frame in _project.frames) {
      frame.content.remove(id);
    }
    _ensureSelections();
    _markChanged();
  }

  void moveLayer(int from, int to) {
    if (from == to ||
        from < 0 ||
        to < 0 ||
        from >= _project.layers.length ||
        to >= _project.layers.length) {
      return;
    }
    _pushUndo();
    final LayerInfo layer = _project.layers.removeAt(from);
    _project.layers.insert(to, layer);
    _layerIndex = to;
    _markChanged();
  }

  void setLayerVisible(int index, bool visible) {
    _project.layers[index].visible = visible;
    _markChanged();
  }

  void setLayerLocked(int index, bool locked) {
    _project.layers[index].locked = locked;
    _markChanged();
  }

  void setLayerOpacity(int index, double opacity) {
    _project.layers[index].opacity = opacity.clamp(0, 1).toDouble();
    _markChanged();
  }

  void setLayerBlendMode(int index, BlendMode mode) {
    _project.layers[index].blendMode = mode;
    _markChanged();
  }

  void renameLayer(int index, String name) {
    final String trimmed = name.trim();
    if (trimmed.isEmpty) {
      return;
    }
    _project.layers[index].name = trimmed;
    _markChanged();
  }

  // ---------------------------------------------------------------------
  // Playback
  // ---------------------------------------------------------------------

  void togglePlayback() {
    if (_playing) {
      stopPlayback();
    } else {
      startPlayback();
    }
  }

  void startPlayback() {
    if (_project.frames.length < 2) {
      return;
    }
    _playing = true;
    _playTick = 0;
    _frameIndex = 0;
    _restartPlaybackTimer();
    notifyListeners();
  }

  void _restartPlaybackTimer() {
    _playTimer?.cancel();
    final int micros =
        (1000000 / _project.fps).round().clamp(8000, 1000000).toInt();
    _playTimer = Timer.periodic(Duration(microseconds: micros), (_) {
      _advancePlayback();
    });
  }

  void _advancePlayback() {
    if (_project.frames.isEmpty) {
      return;
    }
    _playTick++;
    while (_playTick >= _project.frames[_frameIndex].hold) {
      _playTick -= _project.frames[_frameIndex].hold;
      _frameIndex = (_frameIndex + 1) % _project.frames.length;
    }
    notifyListeners();
  }

  void stopPlayback() {
    _playTimer?.cancel();
    _playTimer = null;
    _playing = false;
    _playTick = 0;
    notifyListeners();
  }

  // ---------------------------------------------------------------------
  // Undo / redo
  // ---------------------------------------------------------------------

  bool get canUndo => _undoStack.isNotEmpty;
  bool get canRedo => _redoStack.isNotEmpty;

  String _snapshot() => jsonEncode(<String, dynamic>{
        'project': _project.toJson(),
        'frame': _frameIndex,
        'layer': _layerIndex,
      });

  /// Records the current state so the next change can be undone. Useful for
  /// sliders that call [setLayerOpacity] many times while dragging.
  void checkpoint() => _pushUndo();

  void _pushUndo() {
    _undoStack.add(_snapshot());
    if (_undoStack.length > _maxHistory) {
      _undoStack.removeAt(0);
    }
    _redoStack.clear();
  }

  void undo() {
    if (_undoStack.isEmpty) {
      return;
    }
    _redoStack.add(_snapshot());
    _restore(_undoStack.removeLast());
    notifyListeners();
  }

  void redo() {
    if (_redoStack.isEmpty) {
      return;
    }
    _undoStack.add(_snapshot());
    _restore(_redoStack.removeLast());
    notifyListeners();
  }

  void _restore(String snapshot) {
    final Map<String, dynamic> data =
        jsonDecode(snapshot) as Map<String, dynamic>;
    _project = AnimationProject.fromJson(
      data['project'] as Map<String, dynamic>,
    );
    _frameIndex = (data['frame'] as int?) ?? 0;
    _layerIndex = (data['layer'] as int?) ?? 0;
    _ensureSelections();
    _dirty = true;
  }

  @override
  void dispose() {
    _playTimer?.cancel();
    super.dispose();
  }
}

int _idCounter = 0;

String _newId() {
  _idCounter++;
  return '${DateTime.now().microsecondsSinceEpoch}_$_idCounter';
}
