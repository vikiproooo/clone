import 'dart:async';

import 'package:flutter/material.dart';

import '../models/animation.dart';
import '../services/project_store.dart';
import '../services/raster_cache.dart';
import '../state/editor_controller.dart';
import '../theme/app_theme.dart';
import '../widgets/brush_settings_sheet.dart';
import '../widgets/color_picker_sheet.dart';
import '../widgets/drawing_canvas.dart';
import '../widgets/layers_sheet.dart';
import '../widgets/timeline_panel.dart';

class EditorScreen extends StatefulWidget {
  const EditorScreen({
    super.key,
    required this.project,
    required this.store,
  });

  final AnimationProject project;
  final ProjectStore store;

  @override
  State<EditorScreen> createState() => _EditorScreenState();
}

class _EditorScreenState extends State<EditorScreen>
    with WidgetsBindingObserver {
  late final EditorController _controller;
  Timer? _autosaveTimer;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _controller = EditorController(widget.project);
    _controller.addListener(_onControllerChanged);
    RasterCache.preloadProject(widget.project);
  }

  void _onControllerChanged() {
    _autosaveTimer?.cancel();
    _autosaveTimer = Timer(const Duration(seconds: 2), _save);
    if (mounted) {
      setState(() {});
    }
  }

  Future<void> _save() async {
    await widget.store.save(_controller.project);
    _controller.markSaved();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.paused ||
        state == AppLifecycleState.inactive) {
      _save();
    }
  }

  Future<void> _close() async {
    _autosaveTimer?.cancel();
    await _save();
    if (mounted) {
      Navigator.of(context).pop();
    }
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _autosaveTimer?.cancel();
    _controller.removeListener(_onControllerChanged);
    // Best effort save for system back / route removal.
    widget.store.save(_controller.project);
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      backgroundColor: AppColors.background,
      appBar: AppBar(
        leading: IconButton(
          onPressed: _close,
          icon: const Icon(Icons.arrow_back_rounded),
        ),
        titleSpacing: 0,
        title: GestureDetector(
          onTap: _renameProject,
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: <Widget>[
              Text(
                _controller.project.name,
                style: const TextStyle(
                  fontSize: 16,
                  fontWeight: FontWeight.w700,
                ),
              ),
              Text(
                '${_controller.project.width} × ${_controller.project.height}',
                style: const TextStyle(
                  fontSize: 10.5,
                  color: AppColors.textMuted,
                ),
              ),
            ],
          ),
        ),
        actions: <Widget>[
          IconButton(
            onPressed: _controller.canUndo ? _controller.undo : null,
            icon: const Icon(Icons.undo_rounded),
            tooltip: 'Undo',
          ),
          IconButton(
            onPressed: _controller.canRedo ? _controller.redo : null,
            icon: const Icon(Icons.redo_rounded),
            tooltip: 'Redo',
          ),
          PopupMenuButton<String>(
            icon: const Icon(Icons.more_vert_rounded),
            color: AppColors.surfaceHigh,
            onSelected: _onMenuSelected,
            itemBuilder: (BuildContext context) =>
                <PopupMenuEntry<String>>[
              PopupMenuItem<String>(
                value: 'onion',
                child: _menuRow(
                  Icons.layers_outlined,
                  _controller.onionSkinEnabled ? 'Hide onion skin' : 'Onion skin',
                ),
              ),
              PopupMenuItem<String>(
                value: 'grid',
                child: _menuRow(
                  Icons.grid_4x4_rounded,
                  _controller.gridEnabled ? 'Hide grid' : 'Show grid',
                ),
              ),
              PopupMenuItem<String>(
                value: 'mirror',
                child: _menuRow(
                  Icons.flip_rounded,
                  _controller.mirrorEnabled ? 'Disable mirror' : 'Mirror drawing',
                ),
              ),
              PopupMenuItem<String>(
                value: 'settings',
                child: _menuRow(Icons.settings_outlined, 'Project settings'),
              ),
              PopupMenuItem<String>(
                value: 'clear',
                child: _menuRow(Icons.layers_clear_rounded, 'Clear layer'),
              ),
            ],
          ),
        ],
      ),
      body: Column(
        children: <Widget>[
          Expanded(
            child: Container(
              margin: const EdgeInsets.all(8),
              decoration: BoxDecoration(
                color: const Color(0xFF0E0E12),
                borderRadius: BorderRadius.circular(16),
                border: Border.all(color: AppColors.border),
              ),
              clipBehavior: Clip.antiAlias,
              child: DrawingCanvas(controller: _controller),
            ),
          ),
          _buildToolBar(),
          TimelinePanel(controller: _controller),
        ],
      ),
    );
  }

  Widget _menuRow(IconData icon, String label) {
    return Row(
      children: <Widget>[
        Icon(icon, size: 19, color: AppColors.textMuted),
        const SizedBox(width: 10),
        Text(label),
      ],
    );
  }

  void _onMenuSelected(String value) {
    switch (value) {
      case 'onion':
        _controller.toggleOnionSkin();
        break;
      case 'grid':
        _controller.toggleGrid();
        break;
      case 'mirror':
        _controller.toggleMirror();
        break;
      case 'settings':
        _openProjectSettings();
        break;
      case 'clear':
        _controller.clearLayer();
        break;
    }
  }

  Widget _buildToolBar() {
    const List<({DrawTool tool, IconData icon, String label})> tools =
        <({DrawTool tool, IconData icon, String label})>[
      (tool: DrawTool.brush, icon: Icons.brush_rounded, label: 'Brush'),
      (tool: DrawTool.eraser, icon: Icons.auto_fix_normal_rounded, label: 'Eraser'),
      (tool: DrawTool.fill, icon: Icons.format_color_fill_rounded, label: 'Fill'),
      (tool: DrawTool.shapes, icon: Icons.category_rounded, label: 'Shapes'),
      (tool: DrawTool.text, icon: Icons.text_fields_rounded, label: 'Text'),
      (tool: DrawTool.lasso, icon: Icons.gesture_rounded, label: 'Lasso'),
      (tool: DrawTool.eyedropper, icon: Icons.colorize_rounded, label: 'Pick'),
      (tool: DrawTool.move, icon: Icons.open_with_rounded, label: 'Move'),
    ];

    return Container(
      color: AppColors.surface,
      child: Column(
        children: <Widget>[
          SizedBox(
            height: 54,
            child: ListView(
              scrollDirection: Axis.horizontal,
              padding: const EdgeInsets.symmetric(horizontal: 8),
              children: <Widget>[
                for (final ({DrawTool tool, IconData icon, String label}) item
                    in tools)
                  Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 2,
                      vertical: 7,
                    ),
                    child: InkWell(
                      borderRadius: BorderRadius.circular(12),
                      onTap: () => _controller.setTool(item.tool),
                      child: Container(
                        width: 52,
                        decoration: BoxDecoration(
                          color: _controller.tool == item.tool
                              ? AppColors.accent.withValues(alpha: 0.18)
                              : Colors.transparent,
                          borderRadius: BorderRadius.circular(12),
                          border: Border.all(
                            color: _controller.tool == item.tool
                                ? AppColors.accent
                                : Colors.transparent,
                          ),
                        ),
                        child: Column(
                          mainAxisAlignment: MainAxisAlignment.center,
                          children: <Widget>[
                            Icon(
                              item.icon,
                              size: 21,
                              color: _controller.tool == item.tool
                                  ? AppColors.accentSoft
                                  : AppColors.textMuted,
                            ),
                            const SizedBox(height: 2),
                            Text(
                              item.label,
                              style: TextStyle(
                                fontSize: 9,
                                color: _controller.tool == item.tool
                                    ? AppColors.accentSoft
                                    : AppColors.textMuted,
                              ),
                            ),
                          ],
                        ),
                      ),
                    ),
                  ),
              ],
            ),
          ),
          const Divider(height: 1),
          SizedBox(
            height: 52,
            child: Row(
              children: <Widget>[
                const SizedBox(width: 8),
                _ColorButton(
                  color: _controller.color,
                  onTap: _openColorPicker,
                ),
                const SizedBox(width: 6),
                InkWell(
                  borderRadius: BorderRadius.circular(10),
                  onTap: _openBrushSettings,
                  child: Padding(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 8,
                      vertical: 6,
                    ),
                    child: Row(
                      children: <Widget>[
                        Container(
                          width: 20,
                          height: 20,
                          decoration: BoxDecoration(
                            shape: BoxShape.circle,
                            color: _controller.color,
                            border: Border.all(color: Colors.white24),
                          ),
                        ),
                        const SizedBox(width: 6),
                        Text(
                          _controller.brushSize.round().toString(),
                          style: const TextStyle(
                            color: AppColors.text,
                            fontSize: 12,
                            fontWeight: FontWeight.w600,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
                IconButton(
                  onPressed: _openBrushSettings,
                  icon: const Icon(Icons.tune_rounded, size: 20),
                  color: AppColors.textMuted,
                  tooltip: 'Brush settings',
                ),
                const Spacer(),
                IconButton(
                  onPressed: _controller.toggleMirror,
                  icon: const Icon(Icons.flip_rounded),
                  color: _controller.mirrorEnabled
                      ? AppColors.accent
                      : AppColors.textMuted,
                  tooltip: 'Mirror',
                ),
                IconButton(
                  onPressed: _openLayers,
                  icon: const Icon(Icons.layers_rounded),
                  color: AppColors.textMuted,
                  tooltip: 'Layers',
                ),
                const SizedBox(width: 4),
              ],
            ),
          ),
        ],
      ),
    );
  }

  Future<void> _openColorPicker() async {
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (BuildContext context) =>
          ColorPickerSheet(controller: _controller),
    );
  }

  Future<void> _openBrushSettings() async {
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (BuildContext context) =>
          BrushSettingsSheet(controller: _controller),
    );
  }

  Future<void> _openLayers() async {
    await showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (BuildContext context) =>
          LayersSheet(controller: _controller),
    );
  }

  void _renameProject() {
    final TextEditingController textController =
        TextEditingController(text: _controller.project.name);
    showDialog<void>(
      context: context,
      builder: (BuildContext context) => AlertDialog(
        backgroundColor: AppColors.surface,
        title: const Text('Rename project'),
        content: TextField(
          controller: textController,
          autofocus: true,
          decoration: const InputDecoration(hintText: 'Project name'),
        ),
        actions: <Widget>[
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () {
              _controller.renameProject(textController.text);
              Navigator.pop(context);
            },
            child: const Text('Save'),
          ),
        ],
      ),
    );
  }

  void _openProjectSettings() {
    showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      builder: (BuildContext context) => _ProjectSettingsSheet(
        controller: _controller,
      ),
    );
  }
}

class _ColorButton extends StatelessWidget {
  const _ColorButton({required this.color, required this.onTap});

  final Color color;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return InkWell(
      onTap: onTap,
      borderRadius: BorderRadius.circular(10),
      child: Container(
        width: 40,
        height: 40,
        padding: const EdgeInsets.all(4),
        decoration: BoxDecoration(
          borderRadius: BorderRadius.circular(10),
          border: Border.all(color: AppColors.border),
        ),
        child: Container(
          decoration: BoxDecoration(
            color: color,
            shape: BoxShape.circle,
          ),
        ),
      ),
    );
  }
}

class _ProjectSettingsSheet extends StatefulWidget {
  const _ProjectSettingsSheet({required this.controller});

  final EditorController controller;

  @override
  State<_ProjectSettingsSheet> createState() => _ProjectSettingsSheetState();
}

class _ProjectSettingsSheetState extends State<_ProjectSettingsSheet> {
  late final TextEditingController _nameController;
  late double _fps;
  late Color _background;

  static const List<Color> _backgrounds = <Color>[
    Color(0xFFFFFFFF),
    Color(0xFFF7F1E3),
    Color(0xFF1B1B22),
    Color(0xFF2C3E50),
    Color(0xFFFFF3B0),
    Color(0xFFE8F5E9),
  ];

  @override
  void initState() {
    super.initState();
    _nameController =
        TextEditingController(text: widget.controller.project.name);
    _fps = widget.controller.project.fps;
    _background = widget.controller.project.background;
  }

  @override
  void dispose() {
    _nameController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: EdgeInsets.fromLTRB(
        20,
        16,
        20,
        20 + MediaQuery.viewInsetsOf(context).bottom,
      ),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          const Text(
            'Project settings',
            style: TextStyle(
              color: AppColors.text,
              fontSize: 18,
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 16),
          TextField(
            controller: _nameController,
            decoration: const InputDecoration(hintText: 'Project name'),
          ),
          const SizedBox(height: 18),
          Row(
            children: <Widget>[
              const Text(
                'Frame rate',
                style: TextStyle(color: AppColors.textMuted),
              ),
              Expanded(
                child: Slider(
                  value: _fps,
                  min: 1,
                  max: 30,
                  divisions: 29,
                  label: '${_fps.round()} fps',
                  onChanged: (double value) => setState(() => _fps = value),
                ),
              ),
              Text(
                '${_fps.round()} fps',
                style: const TextStyle(color: AppColors.text),
              ),
            ],
          ),
          const SizedBox(height: 8),
          const Text(
            'Background',
            style: TextStyle(color: AppColors.textMuted),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 10,
            children: <Widget>[
              for (final Color color in _backgrounds)
                GestureDetector(
                  onTap: () => setState(() => _background = color),
                  child: Container(
                    width: 36,
                    height: 36,
                    decoration: BoxDecoration(
                      color: color,
                      shape: BoxShape.circle,
                      border: Border.all(
                        color: _background == color
                            ? AppColors.accent
                            : AppColors.border,
                        width: _background == color ? 3 : 1,
                      ),
                    ),
                  ),
                ),
            ],
          ),
          const SizedBox(height: 24),
          SizedBox(
            width: double.infinity,
            child: FilledButton(
              onPressed: () {
                widget.controller
                  ..renameProject(_nameController.text)
                  ..setFps(_fps)
                  ..setBackground(_background);
                Navigator.pop(context);
              },
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.accent,
                foregroundColor: Colors.white,
                padding: const EdgeInsets.symmetric(vertical: 14),
              ),
              child: const Text('Apply'),
            ),
          ),
        ],
      ),
    );
  }
}
