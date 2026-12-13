import 'package:clone/app.dart';
import 'package:clone/services/project_store.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  testWidgets('home screen shows the empty state', (WidgetTester tester) async {
    await tester.pumpWidget(CloneApp(store: MemoryProjectStore()));
    await tester.pumpAndSettle();

    expect(find.text('Clone'), findsOneWidget);
    expect(find.text('Start your first animation'), findsOneWidget);
    expect(find.text('New Project'), findsOneWidget);
  });

  testWidgets('creates a project and opens the editor', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(CloneApp(store: MemoryProjectStore()));
    await tester.pumpAndSettle();

    await tester.tap(find.text('New Project'));
    await tester.pumpAndSettle();

    await tester.enterText(find.byType(TextField).first, 'Bouncing Ball');
    await tester.tap(find.text('Create'));
    await tester.pumpAndSettle();

    expect(find.text('Bouncing Ball'), findsOneWidget);
    expect(find.text('Brush'), findsOneWidget);
    expect(find.text('Hold'), findsOneWidget);
  });
}
