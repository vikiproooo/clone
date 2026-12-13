import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../models/animation.dart';
import '../services/renderer.dart';
import '../state/editor_controller.dart';
import '../theme/app_theme.dart';

/// The drawing surface: handles raw pointer input for drawing, pinch zoom and
/// pan, and paints the current frame together with onion skins and live
/// strokes.
class DrawingCanvas extends StatefulWidget {
  const DrawingCanvas({super.key, required this.controller});

  final EditorController controller;

  @override
  State<DrawingCanvas> createState() => _DrawingCanvasState();
}

class _DrawingCanvasState extends State<DrawingCanvas> {
  final Map<int, Offset> _pointers = <int, Offset>{};

  double _scale = 1;
  Offset _offset = Offset.zero;
  Size _viewport = Size.zero;

  bool _transforming = false;
  bool _suppressSingle = false;
  double _startScale = 1;
  Offset _startOffset = Offset.zero;
  Offset _startFocal = Offset.zero;
  double _startDistance = 1;

  StrokeElement? _liveStroke;
  ShapeElement? _liveShape;
  Offset? _downPosition;
  Offset? _lastPoint;

  EditorController get controller => widget.controller;

  @override
  void initState() {
    super.initState();
    controller.addListener(_onControllerChanged);
  }

  @override
  void didUpdateWidget(covariant DrawingCanvas oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (oldWidget.controller != widget.controller) {
      oldWidget.controller.removeListener(_onControllerChanged);
      widget.controller.addListener(_onControllerChanged);
    }
  }

  @override
  void dispose() {
    controller.removeListener(_onControllerChanged);
    super.dispose();
  }

  void _onControllerChanged() {
    if (mounted) {
      setState(() {});
    }
  }

  void _fit(Size viewport) {
    if (viewport == _viewport && _scale != 0) {
      return;
    }
    _viewport = viewport;
    final AnimationProject project = controller.project;
    final double sx = viewport.width / project.width;
    final double sy = viewport.height / project.height;
    _scale = math.min(sx, sy) * 0.92;
    if (_scale <= 0) {
      _scale = 1;
    }
    _offset = Offset(
      (viewport.width - project.width * _scale) / 2,
      (viewport.height - project.height * _scale) / 2,
    );
  }

  Offset _toCanvas(Offset local) => (local - _offset) / _scale;

  Offset _mirror(Offset point) =>
      Offset(controller.project.width - point.dx, point.dy);

  void _onPointerDown(PointerDownEvent event) {
    _pointers[event.pointer] = event.localPosition;
    _downPosition = event.localPosition;
    if (_pointers.length >= 2) {
      _suppressSingle = true;
      _cancelLive();
      _beginTransform();
      return;
    }
    if (_suppressSingle) {
      return;
    }
    _startLive(_toCanvas(event.localPosition), event.pressure);
  }

  void _startLive(Offset point, double pressure) {
    _lastPoint = point;
    switch (controller.tool) {
      case DrawTool.brush:
      case DrawTool.eraser:
        _liveStroke = StrokeElement(
          id: newId(),
          points: <Offset>[point],
          pressures: <double>[
            if (controller.pressureEnabled) pressure.clamp(0.1, 1.0).toDouble(),
          ],
          color: controller.color,
          width: controller.brushSize,
          opacity: controller.brushOpacity,
          eraser: controller.tool == DrawTool.eraser,
          smooth: controller.smoothingEnabled,
        );
      case DrawTool.shapes:
        _liveShape = ShapeElement(
          id: newId(),
          kind: ShapeKind.line,
          start: point,
          end: point,
          color: controller.color,
          width: controller.brushSize,
          opacity: controller.brushOpacity,
        );
      case DrawTool.text:
      case DrawTool.fill:
      case DrawTool.lasso:
      case DrawTool.eyedropper:
      case DrawTool.move:
        break;
    }
    setState(() {});
  }

  void _onPointerMove(PointerMoveEvent event) {
    if (!_pointers.containsKey(event.pointer)) {
      return;
    }
    _pointers[event.pointer] = event.localPosition;
    if (_pointers.length >= 2) {
      _updateTransform();
      return;
    }
    if (_suppressSingle) {
      return;
    }
    final Offset point = _toCanvas(event.localPosition);
    _lastPoint = point;
    final StrokeElement? stroke = _liveStroke;
    if (stroke != null) {
      stroke.points.add(point);
      if (controller.pressureEnabled) {
        stroke.pressures.add(event.pressure.clamp(0.1, 1.0).toDouble());
      }
      setState(() {});
    }
    final ShapeElement? shape = _liveShape;
    if (shape != null) {
      _liveShape = ShapeElement(
        id: shape.id,
        kind: controller.shapeKind,
        start: shape.start,
        end: point,
        color: shape.color,
        width: shape.width,
        opacity: shape.opacity,
        filled: controller.shapeFilled,
      );
      setState(() {});
    }
  }

  void _onPointerUp(PointerUpEvent event) {
    _pointers.remove(event.pointer);
    if (_pointers.length < 2) {
      _transforming = false;
    }
    if (_pointers.isNotEmpty) {
      return;
    }
    final bool wasSuppressed = _suppressSingle;
    _suppressSingle = false;
    if (wasSuppressed) {
      _cancelLive();
      return;
    }
    _commitLive();
  }

  void _onPointerCancel(PointerCancelEvent event) {
    _pointers.remove(event.pointer);
    if (_pointers.isEmpty) {
      _suppressSingle = false;
      _cancelLive();
    }
  }

  void _commitLive() {
    final StrokeElement? stroke = _liveStroke;
    final ShapeElement? shape = _liveShape;
    final Offset? point = _lastPoint;
    _liveStroke = null;
    _liveShape = null;

    if (stroke != null && stroke.points.isNotEmpty) {
      final List<DrawElement> elements = <DrawElement>[stroke];
      if (controller.mirrorEnabled && controller.tool == DrawTool.brush) {
        elements.add(
          StrokeElement(
            id: newId(),
            points: stroke.points.map(_mirror).toList(),
            pressures: List<double>.of(stroke.pressures),
            color: stroke.color,
            width: stroke.width,
            opacity: stroke.opacity,
            smooth: stroke.smooth,
          ),
        );
      }
      controller.addElements(elements);
    } else if (shape != null && (shape.start - shape.end).distance > 1) {
      controller.addElement(shape);
    } else if (point != null) {
      switch (controller.tool) {
        case DrawTool.text:
          _promptText(point);
        case DrawTool.fill:
          controller.fillAt(point);
        case DrawTool.eyedropper:
          controller.pickColorAt(point);
        case DrawTool.brush:
        case DrawTool.eraser:
        case DrawTool.shapes:
        case DrawTool.lasso:
        case DrawTool.move:
          break;
      }
    }
    setState(() {});
  }

  void _cancelLive() {
    _liveStroke = null;
    _liveShape = null;
  }

  void _beginTransform() {
    final List<Offset> points = _pointers.values.toList();
    if (points.length < 2) {
      return;
    }
    _startFocal = (points[0] + points[1]) / 2;
    _startDistance = math.max((points[0] - points[1]).distance, 1.0);
    _startScale = _scale;
    _startOffset = _offset;
    _transforming = true;
  }

  void _updateTransform() {
    if (!_transforming) {
      _beginTransform();
      return;
    }
    final List<Offset> points = _pointers.values.toList();
    if (points.length < 2) {
      return;
    }
    final Offset focal = (points[0] + points[1]) / 2;
    final double distance = (points[0] - points[1]).distance;
    final double newScale = (_startScale * distance / _startDistance)
        .clamp(0.1, 12.0)
        .toDouble();
    final Offset canvasFocal = (_startFocal - _startOffset) / _startScale;
    setState(() {
      _scale = newScale;
      _offset = focal - canvasFocal * newScale;
    });
  }

  Future<void> _promptText(Offset position) async {
    final TextEditingController textController = TextEditingController();
    double fontSize = (controller.brushSize * 4).clamp(14, 200).toDouble();
    final String? text = await showDialog<String>(
      context: context,
      builder: (BuildContext context) {
        return StatefulBuilder(
          builder: (BuildContext context, StateSetter setDialogState) {
            return AlertDialog(
              backgroundColor: AppColors.surface,
              title: const Text('Add text'),
              content: Column(
                mainAxisSize: MainAxisSize.min,
                children: <Widget>[
                  TextField(
                    controller: textController,
                    autofocus: true,
                    maxLines: 4,
                    minLines: 1,
                    decoration: const InputDecoration(
                      hintText: 'Type something…',
                    ),
                  ),
                  const SizedBox(height: 16),
                  Row(
                    children: <Widget>[
                      const Text(
                        'Size',
                        style: TextStyle(color: AppColors.textMuted),
                      ),
                      Expanded(
                        child: Slider(
                          value: fontSize,
                          min: 8,
                          max: 300,
                          onChanged: (double value) {
                            setDialogState(() => fontSize = value);
                          },
                        ),
                      ),
                      Text(
                        fontSize.round().toString(),
                        style: const TextStyle(color: AppColors.textMuted),
                      ),
                    ],
                  ),
                ],
              ),
              actions: <Widget>[
                TextButton(
                  onPressed: () => Navigator.pop(context),
                  child: const Text('Cancel'),
                ),
                FilledButton(
                  onPressed: () =>
                      Navigator.pop(context, textController.text.trim()),
                  child: const Text('Add'),
                ),
              ],
            );
          },
        );
      },
    );
    textController.dispose();
    if (text == null || text.isEmpty) {
      return;
    }
    controller.addElement(
      TextElement(
        id: newId(),
        text: text,
        position: position,
        color: controller.color,
        fontSize: fontSize,
      ),
    );
  }

  @override
  Widget build(BuildContext context) {
    return LayoutBuilder(
      builder: (BuildContext context, BoxConstraints constraints) {
        final Size size = constraints.biggest;
        _fit(size);
        return Listener(
          behavior: HitTestBehavior.opaque,
          onPointerDown: _onPointerDown,
          onPointerMove: _onPointerMove,
          onPointerUp: _onPointerUp,
          onPointerCancel: _onPointerCancel,
          child: CustomPaint(
            size: size,
            painter: _CanvasPainter(
              controller: controller,
              scale: _scale,
              offset: _offset,
              liveStroke: _liveStroke,
              liveShape: _liveShape,
              mirroredStroke: _mirroredLiveStroke(),
            ),
          ),
        );
      },
    );
  }

  StrokeElement? _mirroredLiveStroke() {
    final StrokeElement? stroke = _liveStroke;
    if (stroke == null ||
        !controller.mirrorEnabled ||
        controller.tool != DrawTool.brush) {
      return null;
    }
    return StrokeElement(
      id: 'mirror',
      points: stroke.points.map(_mirror).toList(),
      pressures: List<double>.of(stroke.pressures),
      color: stroke.color,
      width: stroke.width,
      opacity: stroke.opacity,
      smooth: stroke.smooth,
    );
  }
}

class _CanvasPainter extends CustomPainter {
  _CanvasPainter({
    required this.controller,
    required this.scale,
    required this.offset,
    this.liveStroke,
    this.liveShape,
    this.mirroredStroke,
  });

  final EditorController controller;
  final double scale;
  final Offset offset;
  final StrokeElement? liveStroke;
  final ShapeElement? liveShape;
  final StrokeElement? mirroredStroke;

  @override
  void paint(Canvas canvas, Size size) {
    final AnimationProject project = controller.project;
    final Rect rect = Rect.fromLTWH(
      0,
      0,
      project.width.toDouble(),
      project.height.toDouble(),
    );

    canvas.save();
    canvas.translate(offset.dx, offset.dy);
    canvas.scale(scale);

    // Soft shadow behind the paper.
    canvas.drawRect(
      rect.shift(const Offset(0, 4)),
      Paint()
        ..color = Colors.black.withValues(alpha: 0.35)
        ..maskFilter = MaskFilter.blur(BlurStyle.normal, 10),
    );

    canvas.drawRect(rect, Paint()..color = project.background);

    canvas.save();
    canvas.clipRect(rect);

    if (controller.onionSkinEnabled && !controller.isPlaying) {
      _paintOnionSkin(canvas, project, rect);
    }

    paintFrame(canvas, project, controller.currentFrame);

    if (liveStroke != null) {
      paintElement(canvas, liveStroke!);
    }
    if (mirroredStroke != null) {
      paintElement(canvas, mirroredStroke!);
    }
    if (liveShape != null) {
      paintElement(canvas, liveShape!);
    }

    if (controller.gridEnabled) {
      _paintGrid(canvas, rect);
    }

    canvas.restore();

    canvas.drawRect(
      rect,
      Paint()
        ..style = PaintingStyle.stroke
        ..strokeWidth = 1 / scale
        ..color = AppColors.border,
    );

    canvas.restore();
  }

  void _paintOnionSkin(Canvas canvas, AnimationProject project, Rect rect) {
    final int index = controller.frameIndex;
    final List<Frame> frames = project.frames;
    for (int delta = -controller.onionBefore;
        delta <= controller.onionAfter;
        delta++) {
      if (delta == 0) {
        continue;
      }
      final int target = index + delta;
      if (target < 0 || target >= frames.length) {
        continue;
      }
      final double fade =
          (1 - (delta.abs() - 1) * 0.3).clamp(0.25, 1.0).toDouble();
      final double alpha = controller.onionOpacity * fade;
      final Color tint = delta < 0
          ? const Color(0xFFFF4D6D)
          : const Color(0xFF3DDC97);
      canvas.saveLayer(
        rect,
        Paint()
          ..color = Colors.white.withValues(alpha: alpha)
          ..colorFilter = ColorFilter.mode(
            tint.withValues(alpha: 0.35),
            BlendMode.srcATop,
          ),
      );
      paintFrame(canvas, project, frames[target]);
      canvas.restore();
    }
  }

  void _paintGrid(Canvas canvas, Rect rect) {
    final double spacing = math.min(rect.width, rect.height) / 8;
    final Paint paint = Paint()
      ..color = Colors.black.withValues(alpha: 0.12)
      ..strokeWidth = 0.7 / scale;
    for (double x = spacing; x < rect.width; x += spacing) {
      canvas.drawLine(Offset(x, 0), Offset(x, rect.height), paint);
    }
    for (double y = spacing; y < rect.height; y += spacing) {
      canvas.drawLine(Offset(0, y), Offset(rect.width, y), paint);
    }
    final Paint center = Paint()
      ..color = Colors.black.withValues(alpha: 0.22)
      ..strokeWidth = 1.1 / scale;
    canvas.drawLine(
      Offset(rect.width / 2, 0),
      Offset(rect.width / 2, rect.height),
      center,
    );
    canvas.drawLine(
      Offset(0, rect.height / 2),
      Offset(rect.width, rect.height / 2),
      center,
    );
  }

  @override
  bool shouldRepaint(covariant _CanvasPainter oldDelegate) {
    return true;
  }
}
