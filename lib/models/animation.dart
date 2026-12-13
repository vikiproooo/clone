import 'dart:ui';

/// Tools available in the editor.
enum DrawTool { brush, eraser, fill, shapes, text, lasso, eyedropper, move }

/// Shape kinds drawn by the shapes tool.
enum ShapeKind { line, rectangle, ellipse }

String _encodeOffset(Offset offset) => '${offset.dx},${offset.dy}';

Offset _decodeOffset(Object? value) {
  final List<String> parts = (value as String).split(',');
  return Offset(double.parse(parts[0]), double.parse(parts[1]));
}

List<double> _encodePoints(List<Offset> points) {
  final List<double> result = <double>[];
  for (final Offset point in points) {
    result
      ..add(point.dx)
      ..add(point.dy);
  }
  return result;
}

List<Offset> _decodePoints(Object? value) {
  final List<dynamic> raw = value! as List<dynamic>;
  final List<Offset> points = <Offset>[];
  for (int i = 0; i + 1 < raw.length; i += 2) {
    points.add(
      Offset((raw[i] as num).toDouble(), (raw[i + 1] as num).toDouble()),
    );
  }
  return points;
}

/// One drawable item inside a layer.
sealed class DrawElement {
  const DrawElement({required this.id});

  final String id;

  Map<String, dynamic> toJson();

  static DrawElement fromJson(Map<String, dynamic> json) {
    switch (json['type']) {
      case 'stroke':
        return StrokeElement.fromJson(json);
      case 'shape':
        return ShapeElement.fromJson(json);
      case 'text':
        return TextElement.fromJson(json);
      case 'image':
        return ImageElement.fromJson(json);
      default:
        throw FormatException('Unknown element type: ${json['type']}');
    }
  }
}

/// A freehand stroke (brush or eraser).
class StrokeElement extends DrawElement {
  const StrokeElement({
    required super.id,
    required this.points,
    required this.color,
    required this.width,
    this.pressures = const <double>[],
    this.opacity = 1,
    this.eraser = false,
    this.smooth = true,
  });

  final List<Offset> points;
  final List<double> pressures;
  final Color color;
  final double width;
  final double opacity;
  final bool eraser;
  final bool smooth;

  @override
  Map<String, dynamic> toJson() => <String, dynamic>{
        'type': 'stroke',
        'id': id,
        'points': _encodePoints(points),
        'pressures': pressures,
        'color': color.toARGB32(),
        'width': width,
        'opacity': opacity,
        'eraser': eraser,
        'smooth': smooth,
      };

  static StrokeElement fromJson(Map<String, dynamic> json) => StrokeElement(
        id: json['id'] as String,
        points: _decodePoints(json['points']),
        pressures: (json['pressures'] as List<dynamic>? ?? <dynamic>[])
            .map((dynamic value) => (value as num).toDouble())
            .toList(),
        color: Color(json['color'] as int),
        width: (json['width'] as num).toDouble(),
        opacity: (json['opacity'] as num?)?.toDouble() ?? 1,
        eraser: json['eraser'] as bool? ?? false,
        smooth: json['smooth'] as bool? ?? true,
      );
}

/// A geometric shape (line, rectangle or ellipse).
class ShapeElement extends DrawElement {
  const ShapeElement({
    required super.id,
    required this.kind,
    required this.start,
    required this.end,
    required this.color,
    required this.width,
    this.opacity = 1,
    this.filled = false,
  });

  final ShapeKind kind;
  final Offset start;
  final Offset end;
  final Color color;
  final double width;
  final double opacity;
  final bool filled;

  @override
  Map<String, dynamic> toJson() => <String, dynamic>{
        'type': 'shape',
        'id': id,
        'kind': kind.name,
        'start': _encodeOffset(start),
        'end': _encodeOffset(end),
        'color': color.toARGB32(),
        'width': width,
        'opacity': opacity,
        'filled': filled,
      };

  static ShapeElement fromJson(Map<String, dynamic> json) => ShapeElement(
        id: json['id'] as String,
        kind: ShapeKind.values.byName(json['kind'] as String),
        start: _decodeOffset(json['start']),
        end: _decodeOffset(json['end']),
        color: Color(json['color'] as int),
        width: (json['width'] as num).toDouble(),
        opacity: (json['opacity'] as num?)?.toDouble() ?? 1,
        filled: json['filled'] as bool? ?? false,
      );
}

/// A text label placed on the canvas.
class TextElement extends DrawElement {
  const TextElement({
    required super.id,
    required this.text,
    required this.position,
    required this.color,
    required this.fontSize,
    this.fontFamily = 'Roboto',
    this.bold = false,
    this.italic = false,
    this.rotation = 0,
  });

  final String text;
  final Offset position;
  final Color color;
  final double fontSize;
  final String fontFamily;
  final bool bold;
  final bool italic;
  final double rotation;

  @override
  Map<String, dynamic> toJson() => <String, dynamic>{
        'type': 'text',
        'id': id,
        'text': text,
        'position': _encodeOffset(position),
        'color': color.toARGB32(),
        'fontSize': fontSize,
        'fontFamily': fontFamily,
        'bold': bold,
        'italic': italic,
        'rotation': rotation,
      };

  static TextElement fromJson(Map<String, dynamic> json) => TextElement(
        id: json['id'] as String,
        text: json['text'] as String,
        position: _decodeOffset(json['position']),
        color: Color(json['color'] as int),
        fontSize: (json['fontSize'] as num).toDouble(),
        fontFamily: json['fontFamily'] as String? ?? 'Roboto',
        bold: json['bold'] as bool? ?? false,
        italic: json['italic'] as bool? ?? false,
        rotation: (json['rotation'] as num?)?.toDouble() ?? 0,
      );
}

/// A raster image (imported picture or a fill result) placed on the canvas.
class ImageElement extends DrawElement {
  const ImageElement({
    required super.id,
    required this.pngBase64,
    required this.bounds,
    this.opacity = 1,
  });

  final String pngBase64;
  final Rect bounds;
  final double opacity;

  @override
  Map<String, dynamic> toJson() => <String, dynamic>{
        'type': 'image',
        'id': id,
        'png': pngBase64,
        'bounds': <double>[
          bounds.left,
          bounds.top,
          bounds.width,
          bounds.height,
        ],
        'opacity': opacity,
      };

  static ImageElement fromJson(Map<String, dynamic> json) {
    final List<dynamic> bounds = json['bounds'] as List<dynamic>;
    return ImageElement(
      id: json['id'] as String,
      pngBase64: json['png'] as String,
      bounds: Rect.fromLTWH(
        (bounds[0] as num).toDouble(),
        (bounds[1] as num).toDouble(),
        (bounds[2] as num).toDouble(),
        (bounds[3] as num).toDouble(),
      ),
      opacity: (json['opacity'] as num?)?.toDouble() ?? 1,
    );
  }
}

/// Metadata for one animation layer. The layer's drawings live in each frame.
class LayerInfo {
  LayerInfo({
    required this.id,
    required this.name,
    this.visible = true,
    this.locked = false,
    this.opacity = 1,
    this.blendMode = BlendMode.srcOver,
  });

  final String id;
  String name;
  bool visible;
  bool locked;
  double opacity;
  BlendMode blendMode;

  Map<String, dynamic> toJson() => <String, dynamic>{
        'id': id,
        'name': name,
        'visible': visible,
        'locked': locked,
        'opacity': opacity,
        'blendMode': blendMode.name,
      };

  static LayerInfo fromJson(Map<String, dynamic> json) => LayerInfo(
        id: json['id'] as String,
        name: json['name'] as String,
        visible: json['visible'] as bool? ?? true,
        locked: json['locked'] as bool? ?? false,
        opacity: (json['opacity'] as num?)?.toDouble() ?? 1,
        blendMode: BlendMode.values.byName(
          json['blendMode'] as String? ?? 'srcOver',
        ),
      );
}

/// One animation frame. [content] maps a layer id to its elements (bottom
/// first). [hold] is how many playback ticks the frame stays on screen.
class Frame {
  Frame({required this.id, this.hold = 1, Map<String, List<DrawElement>>? content})
      : content = content ?? <String, List<DrawElement>>{};

  final String id;
  int hold;
  final Map<String, List<DrawElement>> content;

  List<DrawElement> elementsFor(String layerId) =>
      content[layerId] ?? const <DrawElement>[];

  Map<String, dynamic> toJson() => <String, dynamic>{
        'id': id,
        'hold': hold,
        'content': content.map(
          (String layerId, List<DrawElement> elements) => MapEntry<String, dynamic>(
            layerId,
            elements.map((DrawElement element) => element.toJson()).toList(),
          ),
        ),
      };

  static Frame fromJson(Map<String, dynamic> json) {
    final Map<String, dynamic> rawContent =
        (json['content'] as Map<String, dynamic>?) ?? <String, dynamic>{};
    return Frame(
      id: json['id'] as String,
      hold: json['hold'] as int? ?? 1,
      content: rawContent.map(
        (String layerId, dynamic value) => MapEntry<String, List<DrawElement>>(
          layerId,
          (value as List<dynamic>)
              .map(
                (dynamic element) =>
                    DrawElement.fromJson(element as Map<String, dynamic>),
              )
              .toList(),
        ),
      ),
    );
  }
}

/// A complete animation project.
class AnimationProject {
  AnimationProject({
    required this.id,
    required this.name,
    required this.width,
    required this.height,
    required this.layers,
    required this.frames,
    this.fps = 12,
    this.background = const Color(0xFFFFFFFF),
    DateTime? createdAt,
    DateTime? updatedAt,
  })  : createdAt = createdAt ?? DateTime.now(),
        updatedAt = updatedAt ?? DateTime.now();

  final String id;
  String name;
  final int width;
  final int height;
  double fps;
  Color background;
  final List<LayerInfo> layers;
  final List<Frame> frames;
  final DateTime createdAt;
  DateTime updatedAt;

  /// Layers are stored top first, so painting walks the list backwards.
  Iterable<LayerInfo> get paintOrder => layers.reversed;

  int get durationTicks {
    int total = 0;
    for (final Frame frame in frames) {
      total += frame.hold;
    }
    return total;
  }

  double get durationSeconds => durationTicks / fps;

  /// Creates a fresh copy with a new identity, for the “Duplicate” action.
  AnimationProject duplicate({String? name}) {
    final Map<String, dynamic> data = toJson();
    data['id'] = newId();
    data['name'] = name ?? '${this.name} copy';
    data['createdAt'] = DateTime.now().toIso8601String();
    data['updatedAt'] = DateTime.now().toIso8601String();
    return AnimationProject.fromJson(data);
  }

  static AnimationProject empty({
    required String name,
    int width = 1920,
    int height = 1080,
    double fps = 12,
  }) {
    final LayerInfo layer = LayerInfo(id: newId(), name: 'Layer 1');
    return AnimationProject(
      id: newId(),
      name: name,
      width: width,
      height: height,
      fps: fps,
      layers: <LayerInfo>[layer],
      frames: <Frame>[Frame(id: newId())..content[layer.id] = <DrawElement>[]],
    );
  }

  Map<String, dynamic> toJson() => <String, dynamic>{
        'version': 1,
        'id': id,
        'name': name,
        'width': width,
        'height': height,
        'fps': fps,
        'background': background.toARGB32(),
        'createdAt': createdAt.toIso8601String(),
        'updatedAt': updatedAt.toIso8601String(),
        'layers': layers.map((LayerInfo layer) => layer.toJson()).toList(),
        'frames': frames.map((Frame frame) => frame.toJson()).toList(),
      };

  static AnimationProject fromJson(Map<String, dynamic> json) {
    return AnimationProject(
      id: json['id'] as String,
      name: json['name'] as String,
      width: json['width'] as int,
      height: json['height'] as int,
      fps: (json['fps'] as num).toDouble(),
      background: Color(json['background'] as int),
      createdAt: DateTime.tryParse(json['createdAt'] as String? ?? ''),
      updatedAt: DateTime.tryParse(json['updatedAt'] as String? ?? ''),
      layers: (json['layers'] as List<dynamic>)
          .map(
            (dynamic layer) =>
                LayerInfo.fromJson(layer as Map<String, dynamic>),
          )
          .toList(),
      frames: (json['frames'] as List<dynamic>)
          .map((dynamic frame) => Frame.fromJson(frame as Map<String, dynamic>))
          .toList(),
    );
  }
}

int _idCounter = 0;

String newId() {
  _idCounter++;
  return '${DateTime.now().microsecondsSinceEpoch}_$_idCounter';
}
