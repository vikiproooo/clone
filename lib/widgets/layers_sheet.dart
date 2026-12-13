import 'package:flutter/material.dart';

import '../models/animation.dart';
import '../state/editor_controller.dart';
import '../theme/app_theme.dart';

/// Layer list with visibility, locking, opacity, blending and ordering.
class LayersSheet extends StatelessWidget {
  const LayersSheet({super.key, required this.controller});

  final EditorController controller;

  static const List<({BlendMode mode, String label})> _blendModes =
      <({BlendMode mode, String label})>[
    (mode: BlendMode.srcOver, label: 'Normal'),
    (mode: BlendMode.multiply, label: 'Multiply'),
    (mode: BlendMode.screen, label: 'Screen'),
    (mode: BlendMode.overlay, label: 'Overlay'),
    (mode: BlendMode.darken, label: 'Darken'),
    (mode: BlendMode.lighten, label: 'Lighten'),
    (mode: BlendMode.plus, label: 'Glow'),
    (mode: BlendMode.difference, label: 'Difference'),
    (mode: BlendMode.hue, label: 'Hue'),
    (mode: BlendMode.saturation, label: 'Saturation'),
    (mode: BlendMode.color, label: 'Color'),
    (mode: BlendMode.luminosity, label: 'Luminosity'),
  ];

  @override
  Widget build(BuildContext context) {
    return ListenableBuilder(
      listenable: controller,
      builder: (BuildContext context, Widget? child) {
        final AnimationProject project = controller.project;
        final LayerInfo selected = controller.currentLayer;
        return SafeArea(
          child: Padding(
            padding: EdgeInsets.only(
              bottom: MediaQuery.viewInsetsOf(context).bottom,
            ),
            child: Column(
              mainAxisSize: MainAxisSize.min,
              children: <Widget>[
                Padding(
                  padding: const EdgeInsets.fromLTRB(20, 14, 8, 4),
                  child: Row(
                    children: <Widget>[
                      const Text(
                        'Layers',
                        style: TextStyle(
                          color: AppColors.text,
                          fontSize: 17,
                          fontWeight: FontWeight.w700,
                        ),
                      ),
                      const Spacer(),
                      IconButton(
                        onPressed: controller.addLayer,
                        icon: const Icon(Icons.add_rounded),
                        tooltip: 'Add layer',
                      ),
                      IconButton(
                        onPressed: controller.duplicateLayer,
                        icon: const Icon(Icons.copy_rounded),
                        tooltip: 'Duplicate layer',
                      ),
                      IconButton(
                        onPressed: project.layers.length > 1
                            ? controller.deleteLayer
                            : null,
                        icon: const Icon(Icons.delete_outline_rounded),
                        tooltip: 'Delete layer',
                      ),
                    ],
                  ),
                ),
                const Divider(height: 1),
                ConstrainedBox(
                  constraints: const BoxConstraints(maxHeight: 260),
                  child: ListView.builder(
                    shrinkWrap: true,
                    itemCount: project.layers.length,
                    itemBuilder: (BuildContext context, int index) {
                      return _LayerRow(
                        controller: controller,
                        index: index,
                        layer: project.layers[index],
                        elementCount: controller.currentFrame
                            .elementsFor(project.layers[index].id)
                            .length,
                      );
                    },
                  ),
                ),
                const Divider(height: 1),
                Padding(
                  padding: const EdgeInsets.fromLTRB(20, 12, 20, 8),
                  child: Column(
                    children: <Widget>[
                      Row(
                        children: <Widget>[
                          const SizedBox(
                            width: 64,
                            child: Text(
                              'Opacity',
                              style: TextStyle(
                                color: AppColors.textMuted,
                                fontSize: 12,
                              ),
                            ),
                          ),
                          Expanded(
                            child: Slider(
                              value: selected.opacity,
                              onChangeStart: (_) => controller.checkpoint(),
                              onChanged: (double value) =>
                                  controller.setLayerOpacity(
                                controller.layerIndex,
                                value,
                              ),
                            ),
                          ),
                          SizedBox(
                            width: 38,
                            child: Text(
                              '${(selected.opacity * 100).round()}%',
                              style: const TextStyle(
                                color: AppColors.text,
                                fontSize: 12,
                              ),
                            ),
                          ),
                        ],
                      ),
                      Row(
                        children: <Widget>[
                          const SizedBox(
                            width: 64,
                            child: Text(
                              'Blend',
                              style: TextStyle(
                                color: AppColors.textMuted,
                                fontSize: 12,
                              ),
                            ),
                          ),
                          const SizedBox(width: 8),
                          Expanded(
                            child: DropdownButton<BlendMode>(
                              value: _blendModes.any(
                                (({BlendMode mode, String label}) entry) =>
                                    entry.mode == selected.blendMode,
                              )
                                  ? selected.blendMode
                                  : BlendMode.srcOver,
                              isExpanded: true,
                              dropdownColor: AppColors.surfaceHigh,
                              underline: const SizedBox.shrink(),
                              items: _blendModes
                                  .map(
                                    (({BlendMode mode, String label}) entry) =>
                                        DropdownMenuItem<BlendMode>(
                                      value: entry.mode,
                                      child: Text(entry.label),
                                    ),
                                  )
                                  .toList(),
                              onChanged: (BlendMode? mode) {
                                if (mode != null) {
                                  controller.setLayerBlendMode(
                                    controller.layerIndex,
                                    mode,
                                  );
                                }
                              },
                            ),
                          ),
                        ],
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }
}

class _LayerRow extends StatelessWidget {
  const _LayerRow({
    required this.controller,
    required this.index,
    required this.layer,
    required this.elementCount,
  });

  final EditorController controller;
  final int index;
  final LayerInfo layer;
  final int elementCount;

  @override
  Widget build(BuildContext context) {
    final bool selected = index == controller.layerIndex;
    return Material(
      color: selected
          ? AppColors.accent.withValues(alpha: 0.12)
          : Colors.transparent,
      child: InkWell(
        onTap: () => controller.selectLayer(index),
        onLongPress: () => _rename(context),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 2),
          child: Row(
            children: <Widget>[
              IconButton(
                visualDensity: VisualDensity.compact,
                onPressed: () =>
                    controller.setLayerVisible(index, !layer.visible),
                icon: Icon(
                  layer.visible
                      ? Icons.visibility_rounded
                      : Icons.visibility_off_rounded,
                  size: 19,
                ),
                color: layer.visible ? AppColors.text : AppColors.textMuted,
              ),
              IconButton(
                visualDensity: VisualDensity.compact,
                onPressed: () =>
                    controller.setLayerLocked(index, !layer.locked),
                icon: Icon(
                  layer.locked
                      ? Icons.lock_rounded
                      : Icons.lock_open_rounded,
                  size: 18,
                ),
                color: layer.locked ? AppColors.accent : AppColors.textMuted,
              ),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: <Widget>[
                    Text(
                      layer.name,
                      maxLines: 1,
                      overflow: TextOverflow.ellipsis,
                      style: TextStyle(
                        color: selected ? AppColors.accentSoft : AppColors.text,
                        fontSize: 13,
                        fontWeight:
                            selected ? FontWeight.w700 : FontWeight.w500,
                      ),
                    ),
                    Text(
                      '$elementCount drawing${elementCount == 1 ? '' : 's'}'
                      '${layer.blendMode != BlendMode.srcOver ? ' · ${layer.blendMode.name}' : ''}',
                      style: const TextStyle(
                        color: AppColors.textMuted,
                        fontSize: 10.5,
                      ),
                    ),
                  ],
                ),
              ),
              IconButton(
                visualDensity: VisualDensity.compact,
                onPressed: index > 0
                    ? () => controller.moveLayer(index, index - 1)
                    : null,
                icon: const Icon(Icons.arrow_upward_rounded, size: 17),
                color: AppColors.textMuted,
              ),
              IconButton(
                visualDensity: VisualDensity.compact,
                onPressed: index < controller.project.layers.length - 1
                    ? () => controller.moveLayer(index, index + 1)
                    : null,
                icon: const Icon(Icons.arrow_downward_rounded, size: 17),
                color: AppColors.textMuted,
              ),
            ],
          ),
        ),
      ),
    );
  }

  Future<void> _rename(BuildContext context) async {
    final TextEditingController textController =
        TextEditingController(text: layer.name);
    final String? name = await showDialog<String>(
      context: context,
      builder: (BuildContext context) => AlertDialog(
        backgroundColor: AppColors.surface,
        title: const Text('Rename layer'),
        content: TextField(
          controller: textController,
          autofocus: true,
          decoration: const InputDecoration(hintText: 'Layer name'),
        ),
        actions: <Widget>[
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () =>
                Navigator.pop(context, textController.text.trim()),
            child: const Text('Save'),
          ),
        ],
      ),
    );
    textController.dispose();
    if (name != null && name.isNotEmpty) {
      controller.renameLayer(index, name);
    }
  }
}
