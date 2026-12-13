import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../models/animation.dart';
import '../services/renderer.dart';
import '../state/editor_controller.dart';
import '../theme/app_theme.dart';

/// The frame timeline with playback controls and per-frame actions.
class TimelinePanel extends StatelessWidget {
  const TimelinePanel({super.key, required this.controller});

  final EditorController controller;

  @override
  Widget build(BuildContext context) {
    final AnimationProject project = controller.project;
    final Frame frame = controller.currentFrame;
    return Container(
      color: AppColors.surface,
      padding: EdgeInsets.only(bottom: MediaQuery.paddingOf(context).bottom),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        children: <Widget>[
          SizedBox(
            height: 44,
            child: Row(
              children: <Widget>[
                IconButton(
                  onPressed: controller.togglePlayback,
                  icon: Icon(
                    controller.isPlaying
                        ? Icons.pause_rounded
                        : Icons.play_arrow_rounded,
                  ),
                  color: AppColors.accent,
                  iconSize: 27,
                  tooltip: 'Play',
                ),
                Text(
                  '${project.fps.round()} fps',
                  style: const TextStyle(
                    color: AppColors.textMuted,
                    fontSize: 12,
                  ),
                ),
                const SizedBox(width: 4),
                IconButton(
                  onPressed: controller.toggleOnionSkin,
                  onLongPress: () => _openOnionSettings(context),
                  icon: const Icon(Icons.blur_on_rounded),
                  color: controller.onionSkinEnabled
                      ? AppColors.accent
                      : AppColors.textMuted,
                  tooltip: 'Onion skin',
                ),
                IconButton(
                  onPressed: controller.toggleGrid,
                  icon: const Icon(Icons.grid_4x4_rounded),
                  color: controller.gridEnabled
                      ? AppColors.accent
                      : AppColors.textMuted,
                  tooltip: 'Grid',
                ),
                const Spacer(),
                IconButton(
                  onPressed: () => controller.addFrame(),
                  icon: const Icon(Icons.add_box_outlined),
                  color: AppColors.textMuted,
                  tooltip: 'Add frame',
                ),
                IconButton(
                  onPressed: () => controller.addFrame(duplicate: true),
                  icon: const Icon(Icons.copy_all_rounded),
                  color: AppColors.textMuted,
                  tooltip: 'Duplicate frame',
                ),
                PopupMenuButton<String>(
                  icon: const Icon(
                    Icons.more_horiz_rounded,
                    color: AppColors.textMuted,
                  ),
                  color: AppColors.surfaceHigh,
                  onSelected: (String value) {
                    switch (value) {
                      case 'delete':
                        controller.deleteFrame();
                        break;
                      case 'copy':
                        controller.copyFrame();
                        break;
                      case 'paste':
                        controller.pasteFrame();
                        break;
                      case 'left':
                        controller.moveFrame(
                          controller.frameIndex,
                          controller.frameIndex - 1,
                        );
                        break;
                      case 'right':
                        controller.moveFrame(
                          controller.frameIndex,
                          controller.frameIndex + 1,
                        );
                        break;
                    }
                  },
                  itemBuilder: (BuildContext context) =>
                      const <PopupMenuEntry<String>>[
                    PopupMenuItem<String>(
                      value: 'copy',
                      child: Text('Copy frame'),
                    ),
                    PopupMenuItem<String>(
                      value: 'paste',
                      child: Text('Paste frame'),
                    ),
                    PopupMenuItem<String>(
                      value: 'left',
                      child: Text('Move frame left'),
                    ),
                    PopupMenuItem<String>(
                      value: 'right',
                      child: Text('Move frame right'),
                    ),
                    PopupMenuItem<String>(
                      value: 'delete',
                      child: Text('Delete frame'),
                    ),
                  ],
                ),
              ],
            ),
          ),
          const Divider(height: 1),
          SizedBox(
            height: 88,
            child: ListView.builder(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 8),
              itemCount: project.frames.length + 1,
              itemBuilder: (BuildContext context, int index) {
                if (index == project.frames.length) {
                  return _AddFrameTile(onTap: () => controller.addFrame());
                }
                return _FrameTile(
                  project: project,
                  frame: project.frames[index],
                  index: index,
                  selected: index == controller.frameIndex,
                  onTap: () => controller.selectFrame(index),
                  onLongPress: () => _showFrameActions(context, index),
                );
              },
            ),
          ),
          SizedBox(
            height: 34,
            child: Row(
              children: <Widget>[
                const SizedBox(width: 12),
                const Text(
                  'Hold',
                  style: TextStyle(
                    color: AppColors.textMuted,
                    fontSize: 11.5,
                  ),
                ),
                IconButton(
                  visualDensity: VisualDensity.compact,
                  onPressed: frame.hold > 1
                      ? () => controller.setFrameHold(frame.hold - 1)
                      : null,
                  icon: const Icon(Icons.remove_rounded, size: 16),
                  color: AppColors.textMuted,
                ),
                Text(
                  '${frame.hold}',
                  style: const TextStyle(
                    color: AppColors.text,
                    fontSize: 12.5,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                IconButton(
                  visualDensity: VisualDensity.compact,
                  onPressed: () => controller.setFrameHold(frame.hold + 1),
                  icon: const Icon(Icons.add_rounded, size: 16),
                  color: AppColors.textMuted,
                ),
                const Spacer(),
                Text(
                  'Frame ${controller.frameIndex + 1}/${project.frames.length}',
                  style: const TextStyle(
                    color: AppColors.textMuted,
                    fontSize: 11.5,
                  ),
                ),
                const SizedBox(width: 12),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _showFrameActions(BuildContext context, int index) async {
    controller.selectFrame(index);
    await showModalBottomSheet<void>(
      context: context,
      builder: (BuildContext context) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: <Widget>[
            ListTile(
              leading: const Icon(Icons.copy_rounded),
              title: const Text('Copy frame'),
              onTap: () {
                controller.copyFrame();
                Navigator.pop(context);
              },
            ),
            ListTile(
              leading: const Icon(Icons.content_paste_rounded),
              title: const Text('Paste frame'),
              onTap: () {
                controller.pasteFrame();
                Navigator.pop(context);
              },
            ),
            ListTile(
              leading: const Icon(Icons.control_point_duplicate_rounded),
              title: const Text('Duplicate frame'),
              onTap: () {
                controller.addFrame(duplicate: true);
                Navigator.pop(context);
              },
            ),
            ListTile(
              leading: const Icon(Icons.delete_outline_rounded),
              title: const Text('Delete frame'),
              onTap: () {
                controller.deleteFrame();
                Navigator.pop(context);
              },
            ),
          ],
        ),
      ),
    );
  }

  Future<void> _openOnionSettings(BuildContext context) async {
    await showModalBottomSheet<void>(
      context: context,
      builder: (BuildContext context) => ListenableBuilder(
        listenable: controller,
        builder: (BuildContext context, Widget? child) {
          return SafeArea(
            child: Padding(
              padding: const EdgeInsets.fromLTRB(20, 16, 20, 20),
              child: Column(
                mainAxisSize: MainAxisSize.min,
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  const Text(
                    'Onion skin',
                    style: TextStyle(
                      color: AppColors.text,
                      fontSize: 16,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 12),
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Enabled'),
                    value: controller.onionSkinEnabled,
                    onChanged: (_) => controller.toggleOnionSkin(),
                  ),
                  _sliderRow(
                    'Frames before',
                    controller.onionBefore.toDouble(),
                    0,
                    5,
                    (double value) =>
                        controller.setOnionBefore(value.round()),
                  ),
                  _sliderRow(
                    'Frames after',
                    controller.onionAfter.toDouble(),
                    0,
                    5,
                    (double value) => controller.setOnionAfter(value.round()),
                  ),
                  _sliderRow(
                    'Opacity',
                    controller.onionOpacity,
                    0.05,
                    1,
                    controller.setOnionOpacity,
                  ),
                ],
              ),
            ),
          );
        },
      ),
    );
  }

  Widget _sliderRow(
    String label,
    double value,
    double min,
    double max,
    ValueChanged<double> onChanged,
  ) {
    return Row(
      children: <Widget>[
        SizedBox(
          width: 110,
          child: Text(
            label,
            style: const TextStyle(color: AppColors.textMuted, fontSize: 12),
          ),
        ),
        Expanded(
          child: Slider(
            value: value.clamp(min, max).toDouble(),
            min: min,
            max: max,
            onChanged: onChanged,
          ),
        ),
        SizedBox(
          width: 32,
          child: Text(
            max <= 5 ? value.round().toString() : value.toStringAsFixed(2),
            style: const TextStyle(color: AppColors.text, fontSize: 12),
          ),
        ),
      ],
    );
  }
}

class _FrameTile extends StatelessWidget {
  const _FrameTile({
    required this.project,
    required this.frame,
    required this.index,
    required this.selected,
    required this.onTap,
    required this.onLongPress,
  });

  final AnimationProject project;
  final Frame frame;
  final int index;
  final bool selected;
  final VoidCallback onTap;
  final VoidCallback onLongPress;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(right: 8),
      child: GestureDetector(
        onTap: onTap,
        onLongPress: onLongPress,
        child: Container(
          width: 64,
          decoration: BoxDecoration(
            color: AppColors.surfaceHigh,
            borderRadius: BorderRadius.circular(8),
            border: Border.all(
              color: selected ? AppColors.accent : AppColors.border,
              width: selected ? 2 : 1,
            ),
          ),
          clipBehavior: Clip.antiAlias,
          child: Stack(
            children: <Widget>[
              Positioned.fill(
                child: Padding(
                  padding: const EdgeInsets.all(3),
                  child: CustomPaint(
                    painter: _FrameThumbPainter(project, frame),
                  ),
                ),
              ),
              Positioned(
                left: 3,
                top: 3,
                child: Container(
                  padding: const EdgeInsets.symmetric(
                    horizontal: 4,
                    vertical: 1,
                  ),
                  decoration: BoxDecoration(
                    color: Colors.black.withValues(alpha: 0.6),
                    borderRadius: BorderRadius.circular(4),
                  ),
                  child: Text(
                    '${index + 1}',
                    style: const TextStyle(
                      color: Colors.white,
                      fontSize: 9,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                ),
              ),
              if (frame.hold > 1)
                Positioned(
                  right: 3,
                  bottom: 3,
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 4,
                      vertical: 1,
                    ),
                    decoration: BoxDecoration(
                      color: AppColors.accent,
                      borderRadius: BorderRadius.circular(4),
                    ),
                    child: Text(
                      '×${frame.hold}',
                      style: const TextStyle(
                        color: Colors.white,
                        fontSize: 9,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

class _AddFrameTile extends StatelessWidget {
  const _AddFrameTile({required this.onTap});

  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      onTap: onTap,
      child: Container(
        width: 64,
        margin: const EdgeInsets.only(right: 8),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(8),
          border: Border.all(color: AppColors.border),
        ),
        child: const Icon(
          Icons.add_rounded,
          color: AppColors.textMuted,
        ),
      ),
    );
  }
}

class _FrameThumbPainter extends CustomPainter {
  _FrameThumbPainter(this.project, this.frame);

  final AnimationProject project;
  final Frame frame;

  @override
  void paint(Canvas canvas, Size size) {
    final double scale = math.min(
      size.width / project.width,
      size.height / project.height,
    );
    final double dx = (size.width - project.width * scale) / 2;
    final double dy = (size.height - project.height * scale) / 2;
    canvas.save();
    canvas.translate(dx, dy);
    canvas.scale(scale);
    final Rect rect = Rect.fromLTWH(
      0,
      0,
      project.width.toDouble(),
      project.height.toDouble(),
    );
    canvas.drawRect(rect, Paint()..color = project.background);
    canvas.clipRect(rect);
    paintFrame(canvas, project, frame);
    canvas.restore();
  }

  @override
  bool shouldRepaint(covariant _FrameThumbPainter oldDelegate) => true;
}
