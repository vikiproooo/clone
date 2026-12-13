import 'dart:math' as math;

import 'package:flutter/material.dart';

import '../models/animation.dart';
import '../state/editor_controller.dart';
import '../theme/app_theme.dart';

/// Brush size, opacity, pressure, smoothing, mirror and shape options.
class BrushSettingsSheet extends StatelessWidget {
  const BrushSettingsSheet({super.key, required this.controller});

  final EditorController controller;

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: controller,
      builder: (BuildContext context, Widget? child) {
        final double preview = math.min(controller.brushSize, 110).toDouble();
        return SafeArea(
          child: SingleChildScrollView(
            padding: const EdgeInsets.fromLTRB(20, 14, 20, 20),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                const Text(
                  'Brush settings',
                  style: TextStyle(
                    color: AppColors.text,
                    fontSize: 17,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 14),
                Center(
                  child: Container(
                    width: 130,
                    height: 130,
                    alignment: Alignment.center,
                    decoration: BoxDecoration(
                      color: AppColors.surfaceHigh,
                      borderRadius: BorderRadius.circular(18),
                      border: Border.all(color: AppColors.border),
                    ),
                    child: Container(
                      width: preview,
                      height: preview,
                      decoration: BoxDecoration(
                        shape: BoxShape.circle,
                        color: controller.color
                            .withValues(alpha: controller.brushOpacity),
                      ),
                    ),
                  ),
                ),
                const SizedBox(height: 16),
                _sliderRow(
                  'Size',
                  controller.brushSize,
                  1,
                  120,
                  '${controller.brushSize.round()} px',
                  controller.setBrushSize,
                ),
                _sliderRow(
                  'Opacity',
                  controller.brushOpacity,
                  0.01,
                  1,
                  '${(controller.brushOpacity * 100).round()}%',
                  controller.setBrushOpacity,
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Pressure sensitivity'),
                  subtitle: const Text(
                    'Vary stroke width with stylus pressure',
                    style: TextStyle(
                      color: AppColors.textMuted,
                      fontSize: 11.5,
                    ),
                  ),
                  value: controller.pressureEnabled,
                  onChanged: (_) => controller.togglePressure(),
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Stroke smoothing'),
                  value: controller.smoothingEnabled,
                  onChanged: (_) => controller.toggleSmoothing(),
                ),
                SwitchListTile(
                  contentPadding: EdgeInsets.zero,
                  title: const Text('Mirror drawing'),
                  value: controller.mirrorEnabled,
                  onChanged: (_) => controller.toggleMirror(),
                ),
                if (controller.tool == DrawTool.shapes) ...<Widget>[
                  const Divider(),
                  const SizedBox(height: 6),
                  const Text(
                    'Shape',
                    style: TextStyle(
                      color: AppColors.textMuted,
                      fontSize: 12,
                      fontWeight: FontWeight.w600,
                    ),
                  ),
                  const SizedBox(height: 8),
                  Wrap(
                    spacing: 8,
                    children: <Widget>[
                      for (final ShapeKind kind in ShapeKind.values)
                        ChoiceChip(
                          selected: controller.shapeKind == kind,
                          onSelected: (_) => controller.setShapeKind(kind),
                          showCheckmark: false,
                          selectedColor:
                              AppColors.accent.withValues(alpha: 0.22),
                          backgroundColor: AppColors.surfaceHigh,
                          label: Text(_shapeLabel(kind)),
                        ),
                    ],
                  ),
                  SwitchListTile(
                    contentPadding: EdgeInsets.zero,
                    title: const Text('Filled shape'),
                    value: controller.shapeFilled,
                    onChanged: (_) => controller.toggleShapeFilled(),
                  ),
                ],
              ],
            ),
          ),
        );
      },
    );
  }

  String _shapeLabel(ShapeKind kind) {
    switch (kind) {
      case ShapeKind.line:
        return 'Line';
      case ShapeKind.rectangle:
        return 'Rectangle';
      case ShapeKind.ellipse:
        return 'Ellipse';
    }
  }

  Widget _sliderRow(
    String label,
    double value,
    double min,
    double max,
    String valueLabel,
    ValueChanged<double> onChanged,
  ) {
    return Row(
      children: <Widget>[
        SizedBox(
          width: 58,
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
          width: 48,
          child: Text(
            valueLabel,
            textAlign: TextAlign.right,
            style: const TextStyle(color: AppColors.text, fontSize: 12),
          ),
        ),
      ],
    );
  }
}
