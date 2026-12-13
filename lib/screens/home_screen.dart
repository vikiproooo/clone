import 'package:flutter/material.dart';

import '../models/animation.dart';
import '../services/project_store.dart';
import '../theme/app_theme.dart';
import 'editor_screen.dart';

class HomeScreen extends StatefulWidget {
  const HomeScreen({super.key, required this.store});

  final ProjectStore store;

  @override
  State<HomeScreen> createState() => _HomeScreenState();
}

class _HomeScreenState extends State<HomeScreen> {
  final List<AnimationProject> _projects = <AnimationProject>[];
  bool _loading = true;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    final List<AnimationProject> projects = await widget.store.loadAll();
    if (!mounted) {
      return;
    }
    setState(() {
      _projects
        ..clear()
        ..addAll(projects);
      _loading = false;
    });
  }

  Future<void> _openProject(AnimationProject project) async {
    await Navigator.of(context).push(
      MaterialPageRoute<void>(
        builder: (BuildContext context) => EditorScreen(
          project: project,
          store: widget.store,
        ),
      ),
    );
    await _load();
  }

  Future<void> _openNewProjectSheet() async {
    final _NewProjectResult? result =
        await showModalBottomSheet<_NewProjectResult>(
      context: context,
      isScrollControlled: true,
      builder: (BuildContext context) => const _NewProjectSheet(),
    );
    if (result == null || !mounted) {
      return;
    }
    final AnimationProject project = AnimationProject.empty(
      name: result.name,
      width: result.canvasSize.width.round(),
      height: result.canvasSize.height.round(),
      fps: result.fps.toDouble(),
    );
    await widget.store.save(project);
    if (!mounted) {
      return;
    }
    await _load();
    if (!mounted) {
      return;
    }
    await _openProject(project);
  }

  void _renameProject(AnimationProject project) {
    final TextEditingController controller =
        TextEditingController(text: project.name);
    showDialog<void>(
      context: context,
      builder: (BuildContext context) => AlertDialog(
        backgroundColor: AppColors.surface,
        title: const Text('Rename project'),
        content: TextField(
          controller: controller,
          autofocus: true,
          textInputAction: TextInputAction.done,
        ),
        actions: <Widget>[
          TextButton(
            onPressed: () => Navigator.pop(context),
            child: const Text('Cancel'),
          ),
          FilledButton(
            onPressed: () async {
              final String name = controller.text.trim();
              if (name.isEmpty) {
                return;
              }
              project.name = name;
              project.updatedAt = DateTime.now();
              await widget.store.save(project);
              if (context.mounted) {
                Navigator.pop(context);
              }
              await _load();
            },
            child: const Text('Save'),
          ),
        ],
      ),
    );
  }

  Future<void> _duplicateProject(AnimationProject project) async {
    await widget.store.save(project.duplicate());
    await _load();
  }

  Future<void> _deleteProject(AnimationProject project) async {
    final bool? confirmed = await showDialog<bool>(
      context: context,
      builder: (BuildContext context) => AlertDialog(
        backgroundColor: AppColors.surface,
        title: const Text('Delete project?'),
        content: Text('“${project.name}” will be permanently deleted.'),
        actions: <Widget>[
          TextButton(
            onPressed: () => Navigator.pop(context, false),
            child: const Text('Cancel'),
          ),
          FilledButton(
            style: FilledButton.styleFrom(backgroundColor: AppColors.danger),
            onPressed: () => Navigator.pop(context, true),
            child: const Text('Delete'),
          ),
        ],
      ),
    );
    if (confirmed != true) {
      return;
    }
    await widget.store.delete(project.id);
    await _load();
    if (!mounted) {
      return;
    }
    ScaffoldMessenger.of(context).showSnackBar(
      SnackBar(content: Text('“${project.name}” deleted')),
    );
  }

  @override
  Widget build(BuildContext context) {
    return Scaffold(
      floatingActionButton: FloatingActionButton.extended(
        onPressed: _openNewProjectSheet,
        backgroundColor: AppColors.accent,
        foregroundColor: Colors.white,
        icon: const Icon(Icons.add_rounded),
        label: const Text('New Project'),
      ),
      body: SafeArea(
        child: CustomScrollView(
          slivers: <Widget>[
            SliverToBoxAdapter(child: _buildHeader(context)),
            if (_loading)
              const SliverFillRemaining(
                hasScrollBody: false,
                child: Center(child: CircularProgressIndicator()),
              )
            else if (_projects.isEmpty)
              SliverFillRemaining(
                hasScrollBody: false,
                child: _buildEmptyState(context),
              )
            else
              SliverPadding(
                padding: const EdgeInsets.fromLTRB(16, 8, 16, 120),
                sliver: SliverGrid.builder(
                  gridDelegate: const SliverGridDelegateWithMaxCrossAxisExtent(
                    maxCrossAxisExtent: 260,
                    mainAxisSpacing: 16,
                    crossAxisSpacing: 16,
                    childAspectRatio: 0.82,
                  ),
                  itemCount: _projects.length,
                  itemBuilder: (BuildContext context, int index) {
                    final AnimationProject project = _projects[index];
                    return _ProjectCard(
                      project: project,
                      gradientIndex: index,
                      onOpen: () => _openProject(project),
                      onRename: () => _renameProject(project),
                      onDuplicate: () => _duplicateProject(project),
                      onDelete: () => _deleteProject(project),
                    );
                  },
                ),
              ),
          ],
        ),
      ),
    );
  }

  Widget _buildHeader(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 16, 12, 20),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Row(
            children: <Widget>[
              Container(
                width: 42,
                height: 42,
                decoration: BoxDecoration(
                  gradient: const LinearGradient(
                    colors: <Color>[AppColors.accent, AppColors.accentSoft],
                    begin: Alignment.topLeft,
                    end: Alignment.bottomRight,
                  ),
                  borderRadius: BorderRadius.circular(13),
                  boxShadow: <BoxShadow>[
                    BoxShadow(
                      color: AppColors.accent.withValues(alpha: 0.35),
                      blurRadius: 18,
                      offset: const Offset(0, 6),
                    ),
                  ],
                ),
                child: const Icon(
                  Icons.play_arrow_rounded,
                  color: Colors.white,
                  size: 28,
                ),
              ),
              const SizedBox(width: 12),
              const Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: <Widget>[
                    Text(
                      'Clone',
                      style: TextStyle(
                        color: AppColors.text,
                        fontSize: 26,
                        fontWeight: FontWeight.w900,
                        letterSpacing: -0.8,
                      ),
                    ),
                    Text(
                      'Frame-by-frame animation',
                      style: TextStyle(
                        color: AppColors.textMuted,
                        fontSize: 12.5,
                      ),
                    ),
                  ],
                ),
              ),
              IconButton(
                onPressed: () {},
                icon: const Icon(Icons.help_outline_rounded),
                color: AppColors.textMuted,
              ),
              IconButton(
                onPressed: () {},
                icon: const Icon(Icons.settings_outlined),
                color: AppColors.textMuted,
              ),
            ],
          ),
          const SizedBox(height: 22),
          _HeroBanner(onCreate: _openNewProjectSheet),
          const SizedBox(height: 24),
          if (_projects.isNotEmpty)
            const Padding(
              padding: EdgeInsets.only(left: 2),
              child: Text(
                'My Projects',
                style: TextStyle(
                  color: AppColors.text,
                  fontSize: 18,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
        ],
      ),
    );
  }

  Widget _buildEmptyState(BuildContext context) {
    return Center(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(32, 0, 32, 96),
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: <Widget>[
            Container(
              width: 130,
              height: 130,
              decoration: BoxDecoration(
                shape: BoxShape.circle,
                gradient: RadialGradient(
                  colors: <Color>[
                    AppColors.accent.withValues(alpha: 0.28),
                    AppColors.accent.withValues(alpha: 0.0),
                  ],
                ),
              ),
              child: const Icon(
                Icons.animation_rounded,
                size: 58,
                color: AppColors.accentSoft,
              ),
            ),
            const SizedBox(height: 8),
            const Text(
              'Start your first animation',
              textAlign: TextAlign.center,
              style: TextStyle(
                color: AppColors.text,
                fontSize: 20,
                fontWeight: FontWeight.w700,
              ),
            ),
            const SizedBox(height: 10),
            const Text(
              'Draw frame by frame, add layers and bring your ideas to life.',
              textAlign: TextAlign.center,
              style: TextStyle(color: AppColors.textMuted, height: 1.5),
            ),
            const SizedBox(height: 24),
            FilledButton.icon(
              onPressed: _openNewProjectSheet,
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.accent,
                foregroundColor: Colors.white,
                padding: const EdgeInsets.symmetric(
                  horizontal: 22,
                  vertical: 14,
                ),
              ),
              icon: const Icon(Icons.add_rounded),
              label: const Text('Create Project'),
            ),
          ],
        ),
      ),
    );
  }
}

class _HeroBanner extends StatelessWidget {
  const _HeroBanner({required this.onCreate});

  final VoidCallback onCreate;

  @override
  Widget build(BuildContext context) {
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(20),
      decoration: BoxDecoration(
        borderRadius: BorderRadius.circular(22),
        gradient: const LinearGradient(
          colors: <Color>[Color(0xFF2A1B3D), Color(0xFF3B1723)],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        border: Border.all(color: AppColors.border),
      ),
      child: Row(
        children: <Widget>[
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: <Widget>[
                const Text(
                  'Bring your drawings to life',
                  style: TextStyle(
                    color: AppColors.text,
                    fontSize: 17,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const SizedBox(height: 6),
                const Text(
                  'Animate frame by frame with layers, onion skin and playback.',
                  style: TextStyle(
                    color: AppColors.textMuted,
                    fontSize: 12.5,
                    height: 1.4,
                  ),
                ),
                const SizedBox(height: 14),
                GestureDetector(
                  onTap: onCreate,
                  child: Container(
                    padding: const EdgeInsets.symmetric(
                      horizontal: 14,
                      vertical: 8,
                    ),
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: BorderRadius.circular(30),
                    ),
                    child: const Row(
                      mainAxisSize: MainAxisSize.min,
                      children: <Widget>[
                        Icon(
                          Icons.play_arrow_rounded,
                          size: 18,
                          color: AppColors.background,
                        ),
                        SizedBox(width: 4),
                        Text(
                          'Start animating',
                          style: TextStyle(
                            color: AppColors.background,
                            fontWeight: FontWeight.w700,
                            fontSize: 12.5,
                          ),
                        ),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),
          const SizedBox(width: 10),
          Transform.rotate(
            angle: -0.12,
            child: Container(
              width: 84,
              height: 100,
              decoration: BoxDecoration(
                color: Colors.white,
                borderRadius: BorderRadius.circular(10),
                boxShadow: const <BoxShadow>[
                  BoxShadow(color: Colors.black38, blurRadius: 16),
                ],
              ),
              child: const Icon(
                Icons.draw_rounded,
                color: AppColors.secondary,
                size: 40,
              ),
            ),
          ),
        ],
      ),
    );
  }
}

class _ProjectCard extends StatelessWidget {
  const _ProjectCard({
    required this.project,
    required this.gradientIndex,
    required this.onOpen,
    required this.onRename,
    required this.onDuplicate,
    required this.onDelete,
  });

  final AnimationProject project;
  final int gradientIndex;
  final VoidCallback onOpen;
  final VoidCallback onRename;
  final VoidCallback onDuplicate;
  final VoidCallback onDelete;

  static const List<List<Color>> _gradients = <List<Color>>[
    <Color>[Color(0xFF3B1F4E), Color(0xFF1E1E2E)],
    <Color>[Color(0xFF14323B), Color(0xFF1E1E2E)],
    <Color>[Color(0xFF3B2A14), Color(0xFF1E1E2E)],
    <Color>[Color(0xFF3B1424), Color(0xFF1E1E2E)],
  ];

  @override
  Widget build(BuildContext context) {
    final List<Color> gradient = _gradients[gradientIndex % _gradients.length];
    return Material(
      color: AppColors.surface,
      borderRadius: BorderRadius.circular(18),
      clipBehavior: Clip.antiAlias,
      child: InkWell(
        onTap: onOpen,
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Expanded(
              child: Stack(
                fit: StackFit.expand,
                children: <Widget>[
                  DecoratedBox(
                    decoration: BoxDecoration(
                      gradient: LinearGradient(
                        colors: gradient,
                        begin: Alignment.topLeft,
                        end: Alignment.bottomRight,
                      ),
                    ),
                  ),
                  Center(
                    child: Icon(
                      Icons.movie_filter_rounded,
                      size: 44,
                      color: Colors.white.withValues(alpha: 0.22),
                    ),
                  ),
                  Positioned(
                    left: 10,
                    bottom: 10,
                    child: Container(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 8,
                        vertical: 3,
                      ),
                      decoration: BoxDecoration(
                        color: Colors.black.withValues(alpha: 0.55),
                        borderRadius: BorderRadius.circular(20),
                      ),
                      child: Text(
                        '${project.frames.length} frames',
                        style: const TextStyle(
                          color: Colors.white,
                          fontSize: 10.5,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                    ),
                  ),
                  Positioned(
                    right: 2,
                    top: 2,
                    child: PopupMenuButton<String>(
                      color: AppColors.surfaceHigh,
                      iconColor: Colors.white,
                      onSelected: (String value) {
                        switch (value) {
                          case 'rename':
                            onRename();
                            break;
                          case 'duplicate':
                            onDuplicate();
                            break;
                          case 'delete':
                            onDelete();
                            break;
                        }
                      },
                      itemBuilder: (BuildContext context) =>
                          const <PopupMenuEntry<String>>[
                        PopupMenuItem<String>(
                          value: 'rename',
                          child: Text('Rename'),
                        ),
                        PopupMenuItem<String>(
                          value: 'duplicate',
                          child: Text('Duplicate'),
                        ),
                        PopupMenuItem<String>(
                          value: 'delete',
                          child: Text('Delete'),
                        ),
                      ],
                    ),
                  ),
                ],
              ),
            ),
            Padding(
              padding: const EdgeInsets.fromLTRB(12, 10, 12, 12),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: <Widget>[
                  Text(
                    project.name,
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      color: AppColors.text,
                      fontWeight: FontWeight.w600,
                      fontSize: 14,
                    ),
                  ),
                  const SizedBox(height: 3),
                  Text(
                    '${project.fps.round()} fps · ${project.width} × ${project.height}',
                    maxLines: 1,
                    overflow: TextOverflow.ellipsis,
                    style: const TextStyle(
                      color: AppColors.textMuted,
                      fontSize: 11.5,
                    ),
                  ),
                ],
              ),
            ),
          ],
        ),
      ),
    );
  }
}

class _NewProjectResult {
  const _NewProjectResult({
    required this.name,
    required this.canvasSize,
    required this.fps,
  });

  final String name;
  final Size canvasSize;
  final int fps;
}

class _CanvasPreset {
  const _CanvasPreset(this.label, this.subtitle, this.size);

  final String label;
  final String subtitle;
  final Size size;
}

class _NewProjectSheet extends StatefulWidget {
  const _NewProjectSheet();

  @override
  State<_NewProjectSheet> createState() => _NewProjectSheetState();
}

class _NewProjectSheetState extends State<_NewProjectSheet> {
  static const List<_CanvasPreset> _presets = <_CanvasPreset>[
    _CanvasPreset('Landscape', '1920 × 1080', Size(1920, 1080)),
    _CanvasPreset('Square', '1080 × 1080', Size(1080, 1080)),
    _CanvasPreset('Portrait', '1080 × 1920', Size(1080, 1920)),
    _CanvasPreset('Story', '1080 × 1350', Size(1080, 1350)),
  ];

  static const List<int> _fpsOptions = <int>[8, 12, 24, 30];

  final TextEditingController _nameController =
      TextEditingController(text: 'My Animation');
  int _presetIndex = 0;
  int _fps = 12;

  @override
  void dispose() {
    _nameController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final EdgeInsets insets = MediaQuery.viewInsetsOf(context);
    return Padding(
      padding: EdgeInsets.fromLTRB(20, 14, 20, 20 + insets.bottom),
      child: Column(
        mainAxisSize: MainAxisSize.min,
        crossAxisAlignment: CrossAxisAlignment.start,
        children: <Widget>[
          Center(
            child: Container(
              width: 42,
              height: 4,
              decoration: BoxDecoration(
                color: AppColors.border,
                borderRadius: BorderRadius.circular(4),
              ),
            ),
          ),
          const SizedBox(height: 18),
          const Text(
            'New Project',
            style: TextStyle(
              color: AppColors.text,
              fontSize: 20,
              fontWeight: FontWeight.w800,
            ),
          ),
          const SizedBox(height: 16),
          TextField(
            controller: _nameController,
            textInputAction: TextInputAction.done,
            decoration: const InputDecoration(
              hintText: 'Project name',
              prefixIcon: Icon(Icons.edit_outlined, color: AppColors.textMuted),
            ),
          ),
          const SizedBox(height: 20),
          const Text(
            'Canvas size',
            style: TextStyle(
              color: AppColors.textMuted,
              fontSize: 12,
              fontWeight: FontWeight.w600,
              letterSpacing: 0.4,
            ),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: List<Widget>.generate(_presets.length, (int index) {
              final _CanvasPreset preset = _presets[index];
              final bool selected = _presetIndex == index;
              return ChoiceChip(
                selected: selected,
                onSelected: (_) => setState(() => _presetIndex = index),
                showCheckmark: false,
                selectedColor: AppColors.accent.withValues(alpha: 0.22),
                backgroundColor: AppColors.surfaceHigh,
                side: BorderSide(
                  color: selected ? AppColors.accent : AppColors.border,
                ),
                label: Column(
                  mainAxisSize: MainAxisSize.min,
                  children: <Widget>[
                    Text(
                      preset.label,
                      style: TextStyle(
                        color: selected ? AppColors.accentSoft : AppColors.text,
                        fontWeight: FontWeight.w600,
                        fontSize: 12.5,
                      ),
                    ),
                    Text(
                      preset.subtitle,
                      style: const TextStyle(
                        color: AppColors.textMuted,
                        fontSize: 10,
                      ),
                    ),
                  ],
                ),
              );
            }),
          ),
          const SizedBox(height: 20),
          const Text(
            'Frame rate',
            style: TextStyle(
              color: AppColors.textMuted,
              fontSize: 12,
              fontWeight: FontWeight.w600,
              letterSpacing: 0.4,
            ),
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: List<Widget>.generate(_fpsOptions.length, (int index) {
              final int value = _fpsOptions[index];
              final bool selected = _fps == value;
              return ChoiceChip(
                selected: selected,
                onSelected: (_) => setState(() => _fps = value),
                showCheckmark: false,
                selectedColor: AppColors.accent.withValues(alpha: 0.22),
                backgroundColor: AppColors.surfaceHigh,
                side: BorderSide(
                  color: selected ? AppColors.accent : AppColors.border,
                ),
                label: Text(
                  '$value fps',
                  style: TextStyle(
                    color: selected ? AppColors.accentSoft : AppColors.text,
                    fontSize: 12,
                  ),
                ),
              );
            }),
          ),
          const SizedBox(height: 24),
          SizedBox(
            width: double.infinity,
            child: FilledButton(
              onPressed: () {
                final String name = _nameController.text.trim();
                Navigator.pop(
                  context,
                  _NewProjectResult(
                    name: name.isEmpty ? 'Untitled' : name,
                    canvasSize: _presets[_presetIndex].size,
                    fps: _fps,
                  ),
                );
              },
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.accent,
                foregroundColor: Colors.white,
                padding: const EdgeInsets.symmetric(vertical: 15),
                textStyle: const TextStyle(
                  fontWeight: FontWeight.w700,
                  fontSize: 15,
                ),
              ),
              child: const Text('Create'),
            ),
          ),
        ],
      ),
    );
  }
}
