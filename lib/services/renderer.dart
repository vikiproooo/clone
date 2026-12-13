import 'dart:ui' as ui;

import 'package:flutter/painting.dart';

import '../models/animation.dart';
import 'raster_cache.dart';

/// Draws a single element onto [canvas] in project coordinates.
void paintElement(ui.Canvas canvas, DrawElement element) {
  switch (element) {
    case final StrokeElement stroke:
      _paintStroke(canvas, stroke);
    case final ShapeElement shape:
      _paintShape(canvas, shape);
    case final TextElement text:
      _paintText(canvas, text);
    case final ImageElement image:
      _paintImage(canvas, image);
  }
}

void _paintStroke(ui.Canvas canvas, StrokeElement stroke) {
  final List<ui.Offset> points = stroke.points;
  if (points.isEmpty) {
    return;
  }

  double pressure = 1;
  if (stroke.pressures.isNotEmpty) {
    double sum = 0;
    for (final double value in stroke.pressures) {
      sum += value;
    }
    pressure = (sum / stroke.pressures.length).clamp(0.15, 2.0).toDouble();
  }

  final ui.Paint paint = ui.Paint()
    ..color = stroke.color.withValues(alpha: stroke.opacity)
    ..strokeWidth = (stroke.width * pressure).clamp(0.4, 2000).toDouble()
    ..strokeCap = ui.StrokeCap.round
    ..strokeJoin = ui.StrokeJoin.round
    ..style = ui.PaintingStyle.stroke
    ..isAntiAlias = true
    ..blendMode = stroke.eraser ? ui.BlendMode.clear : ui.BlendMode.srcOver;

  if (points.length == 1) {
    canvas.drawCircle(points.first, paint.strokeWidth / 2, paint..style = ui.PaintingStyle.fill);
    return;
  }

  final ui.Path path = ui.Path()..moveTo(points.first.dx, points.first.dy);
  if (stroke.smooth && points.length > 2) {
    for (int i = 1; i < points.length - 1; i++) {
      final ui.Offset midpoint = ui.Offset.lerp(points[i], points[i + 1], 0.5)!;
      path.quadraticBezierTo(points[i].dx, points[i].dy, midpoint.dx, midpoint.dy);
    }
    path.lineTo(points.last.dx, points.last.dy);
  } else {
    for (int i = 1; i < points.length; i++) {
      path.lineTo(points[i].dx, points[i].dy);
    }
  }
  canvas.drawPath(path, paint);
}

void _paintShape(ui.Canvas canvas, ShapeElement shape) {
  final ui.Paint paint = ui.Paint()
    ..color = shape.color.withValues(alpha: shape.opacity)
    ..strokeWidth = shape.width
    ..strokeCap = ui.StrokeCap.round
    ..strokeJoin = ui.StrokeJoin.round
    ..style = shape.filled ? ui.PaintingStyle.fill : ui.PaintingStyle.stroke
    ..isAntiAlias = true;
  final ui.Rect rect = ui.Rect.fromPoints(shape.start, shape.end);
  switch (shape.kind) {
    case ShapeKind.line:
      canvas.drawLine(
        shape.start,
        shape.end,
        paint..style = ui.PaintingStyle.stroke,
      );
      break;
    case ShapeKind.rectangle:
      canvas.drawRect(rect, paint);
      break;
    case ShapeKind.ellipse:
      canvas.drawOval(rect, paint);
      break;
  }
}

void _paintText(ui.Canvas canvas, TextElement element) {
  final TextPainter painter = TextPainter(
    text: TextSpan(
      text: element.text,
      style: TextStyle(
        color: element.color,
        fontSize: element.fontSize,
        fontFamily: element.fontFamily,
        fontWeight: element.bold ? ui.FontWeight.w700 : ui.FontWeight.w400,
        fontStyle: element.italic ? ui.FontStyle.italic : ui.FontStyle.normal,
      ),
    ),
    textDirection: ui.TextDirection.ltr,
  )..layout();
  canvas.save();
  canvas.translate(element.position.dx, element.position.dy);
  if (element.rotation != 0) {
    canvas.rotate(element.rotation);
  }
  painter.paint(canvas, ui.Offset.zero);
  canvas.restore();
}

void _paintImage(ui.Canvas canvas, ImageElement element) {
  final ui.Image? image = RasterCache.get(element.pngBase64);
  if (image == null) {
    RasterCache.preload(element.pngBase64);
    return;
  }
  final ui.Paint paint = ui.Paint()
    ..color = const ui.Color(0xFFFFFFFF).withValues(alpha: element.opacity)
    ..filterQuality = ui.FilterQuality.medium;
  canvas.drawImageRect(
    image,
    ui.Rect.fromLTWH(
      0,
      0,
      image.width.toDouble(),
      image.height.toDouble(),
    ),
    element.bounds,
    paint,
  );
}

/// Paints every visible layer of [frame] on top of each other.
void paintFrame(
  ui.Canvas canvas,
  AnimationProject project,
  Frame frame, {
  bool withBackground = false,
}) {
  final ui.Size size =
      ui.Size(project.width.toDouble(), project.height.toDouble());
  if (withBackground) {
    canvas.drawRect(
      ui.Offset.zero & size,
      ui.Paint()..color = project.background,
    );
  }
  for (final LayerInfo layer in project.paintOrder) {
    if (!layer.visible) {
      continue;
    }
    final List<DrawElement> elements = frame.elementsFor(layer.id);
    if (elements.isEmpty) {
      continue;
    }
    canvas.saveLayer(
      ui.Offset.zero & size,
      ui.Paint()
        ..blendMode = layer.blendMode
        ..color = const ui.Color(0xFFFFFFFF).withValues(alpha: layer.opacity),
    );
    for (final DrawElement element in elements) {
      paintElement(canvas, element);
    }
    canvas.restore();
  }
}

/// Rasterises one frame into an image.
Future<ui.Image> renderFrameImage(
  AnimationProject project,
  Frame frame, {
  bool withBackground = true,
  double scale = 1,
}) async {
  final ui.PictureRecorder recorder = ui.PictureRecorder();
  final ui.Canvas canvas = ui.Canvas(recorder);
  if (scale != 1) {
    canvas.scale(scale);
  }
  paintFrame(canvas, project, frame, withBackground: withBackground);
  final ui.Picture picture = recorder.endRecording();
  try {
    return await picture.toImage(
      (project.width * scale).round(),
      (project.height * scale).round(),
    );
  } finally {
    picture.dispose();
  }
}
