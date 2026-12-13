import 'dart:convert';
import 'dart:io';

import 'package:path_provider/path_provider.dart';

import '../models/animation.dart';

/// Persistence for animation projects.
abstract class ProjectStore {
  Future<List<AnimationProject>> loadAll();

  Future<void> save(AnimationProject project);

  Future<void> delete(String id);
}

/// Stores every project as a JSON file in the app's documents directory.
class FileProjectStore implements ProjectStore {
  Future<Directory> _directory() async {
    final Directory base = await getApplicationDocumentsDirectory();
    final Directory directory = Directory('${base.path}/clone_projects');
    if (!await directory.exists()) {
      await directory.create(recursive: true);
    }
    return directory;
  }

  File _fileFor(Directory directory, String id) =>
      File('${directory.path}/$id.json');

  @override
  Future<List<AnimationProject>> loadAll() async {
    final Directory directory = await _directory();
    final List<AnimationProject> projects = <AnimationProject>[];
    await for (final FileSystemEntity entity in directory.list()) {
      if (entity is! File || !entity.path.endsWith('.json')) {
        continue;
      }
      try {
        final Map<String, dynamic> data =
            jsonDecode(await entity.readAsString()) as Map<String, dynamic>;
        projects.add(AnimationProject.fromJson(data));
      } catch (_) {
        // Skip corrupted files instead of losing every other project.
      }
    }
    projects.sort(
      (AnimationProject a, AnimationProject b) =>
          b.updatedAt.compareTo(a.updatedAt),
    );
    return projects;
  }

  @override
  Future<void> save(AnimationProject project) async {
    final Directory directory = await _directory();
    await _fileFor(directory, project.id)
        .writeAsString(jsonEncode(project.toJson()));
  }

  @override
  Future<void> delete(String id) async {
    final Directory directory = await _directory();
    final File file = _fileFor(directory, id);
    if (await file.exists()) {
      await file.delete();
    }
  }
}

/// In-memory store used by tests.
class MemoryProjectStore implements ProjectStore {
  final Map<String, AnimationProject> _projects = <String, AnimationProject>{};

  @override
  Future<List<AnimationProject>> loadAll() async {
    final List<AnimationProject> projects = _projects.values.toList();
    projects.sort(
      (AnimationProject a, AnimationProject b) =>
          b.updatedAt.compareTo(a.updatedAt),
    );
    return projects;
  }

  @override
  Future<void> save(AnimationProject project) async {
    _projects[project.id] = project;
  }

  @override
  Future<void> delete(String id) async {
    _projects.remove(id);
  }
}
