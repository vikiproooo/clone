import 'package:flutter/material.dart';

/// Lightweight project information shown on the home screen.
///
/// The full editable project (frames, layers, drawings) lives in the
/// animation models; this is only what the gallery needs to render a card.
@immutable
class ProjectSummary {
  const ProjectSummary({
    required this.id,
    required this.name,
    required this.frameCount,
    required this.fps,
    required this.width,
    required this.height,
    required this.updatedAt,
  });

  final String id;
  final String name;
  final int frameCount;
  final int fps;
  final int width;
  final int height;
  final DateTime updatedAt;

  String get canvasLabel => '$width × $height';

  ProjectSummary copyWith({String? name, int? frameCount, DateTime? updatedAt}) {
    return ProjectSummary(
      id: id,
      name: name ?? this.name,
      frameCount: frameCount ?? this.frameCount,
      fps: fps,
      width: width,
      height: height,
      updatedAt: updatedAt ?? this.updatedAt,
    );
  }
}
