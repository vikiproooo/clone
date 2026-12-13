import 'package:clone/models/animation.dart';
import 'package:clone/state/editor_controller.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('AnimationProject', () {
    test('serializes and restores drawings', () {
      final AnimationProject project = AnimationProject.empty(
        name: 'Test',
        width: 640,
        height: 480,
      );
      project.frames.first.content[project.layers.first.id] =
          <DrawElement>[
        StrokeElement(
          id: 's1',
          points: <Offset>[Offset.zero, const Offset(10, 10)],
          color: const Color(0xFF112233),
          width: 4,
        ),
        const ShapeElement(
          id: 'sh1',
          kind: ShapeKind.ellipse,
          start: Offset(2, 3),
          end: Offset(20, 30),
          color: Color(0xFFFF0000),
          width: 2,
        ),
        const TextElement(
          id: 't1',
          text: 'Hello',
          position: Offset(5, 5),
          color: Color(0xFF000000),
          fontSize: 24,
        ),
      ];

      final AnimationProject restored =
          AnimationProject.fromJson(project.toJson());
      expect(restored.name, 'Test');
      expect(restored.frames.length, 1);
      final List<DrawElement> elements =
          restored.frames.first.elementsFor(restored.layers.first.id);
      expect(elements.length, 3);
      expect(elements[0], isA<StrokeElement>());
      expect((elements[0] as StrokeElement).points.length, 2);
      expect(elements[1], isA<ShapeElement>());
      expect((elements[2] as TextElement).text, 'Hello');
    });

    test('duplicate creates a new id', () {
      final AnimationProject project = AnimationProject.empty(name: 'A');
      final AnimationProject copy = project.duplicate();
      expect(copy.id, isNot(project.id));
      expect(copy.name, 'A copy');
    });
  });

  group('EditorController', () {
    late EditorController controller;

    setUp(() {
      controller = EditorController(AnimationProject.empty(name: 'Edit'));
    });

    tearDown(() => controller.dispose());

    test('adds elements and undoes them', () {
      controller.addElement(
        StrokeElement(
          id: 'a',
          points: <Offset>[Offset.zero],
          color: const Color(0xFF000000),
          width: 2,
        ),
      );
      expect(controller.currentElements.length, 1);
      expect(controller.canUndo, isTrue);

      controller.undo();
      expect(controller.currentElements, isEmpty);
      expect(controller.canRedo, isTrue);

      controller.redo();
      expect(controller.currentElements.length, 1);
    });

    test('frame and layer operations', () {
      controller.addFrame(duplicate: true);
      expect(controller.project.frames.length, 2);

      controller.addLayer();
      expect(controller.project.layers.length, 2);
      expect(controller.currentFrame.content.length, 2);

      controller.deleteFrame();
      expect(controller.project.frames.length, 1);

      controller.deleteLayer();
      expect(controller.project.layers.length, 1);
    });

    test('frame holds are clamped', () {
      controller.setFrameHold(5);
      expect(controller.currentFrame.hold, 5);
      controller.setFrameHold(0);
      expect(controller.currentFrame.hold, 1);
    });

    test('playback starts and stops', () {
      controller.addFrame();
      controller.startPlayback();
      expect(controller.isPlaying, isTrue);
      controller.stopPlayback();
      expect(controller.isPlaying, isFalse);
    });
  });
}
