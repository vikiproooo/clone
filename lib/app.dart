import 'package:flutter/material.dart';

import 'screens/home_screen.dart';
import 'services/project_store.dart';
import 'theme/app_theme.dart';

class CloneApp extends StatelessWidget {
  const CloneApp({super.key, this.store});

  /// Injectable for tests; defaults to on-device file storage.
  final ProjectStore? store;

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: 'Clone',
      debugShowCheckedModeBanner: false,
      theme: AppTheme.dark,
      home: HomeScreen(store: store ?? FileProjectStore()),
    );
  }
}
