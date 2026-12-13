import 'package:flutter/material.dart';

import '../state/editor_controller.dart';
import '../theme/app_theme.dart';

/// HSV colour picker with palette shortcuts and brush opacity.
class ColorPickerSheet extends StatefulWidget {
  const ColorPickerSheet({super.key, required this.controller});

  final EditorController controller;

  @override
  State<ColorPickerSheet> createState() => _ColorPickerSheetState();
}

class _ColorPickerSheetState extends State<ColorPickerSheet> {
  late HSVColor _hsv;

  static const List<Color> _palette = <Color>[
    Color(0xFF000000),
    Color(0xFF1B1B1F),
    Color(0xFF555561),
    Color(0xFF9E9EAC),
    Color(0xFFFFFFFF),
    Color(0xFFFF5A3C),
    Color(0xFFFF8A5B),
    Color(0xFFFFD23F),
    Color(0xFF35C77B),
    Color(0xFF3DDC97),
    Color(0xFF2F80ED),
    Color(0xFF7C6CFF),
    Color(0xFFE056FD),
    Color(0xFFFF4D6D),
    Color(0xFF7B3F00),
    Color(0xFF00C2CB),
  ];

  @override
  void initState() {
    super.initState();
    _hsv = HSVColor.fromColor(widget.controller.color);
  }

  void _update(HSVColor value) {
    setState(() => _hsv = value);
    widget.controller.setColor(value.toColor());
  }

  String get _hex {
    final int argb = _hsv.toColor().toARGB32();
    return '#${argb.toRadixString(16).padLeft(8, '0').substring(2).toUpperCase()}';
  }

  @override
  Widget build(BuildContext context) {
    return SafeArea(
      child: Padding(
        padding: const EdgeInsets.fromLTRB(20, 14, 20, 20),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: <Widget>[
            Row(
              children: <Widget>[
                const Text(
                  'Color',
                  style: TextStyle(
                    color: AppColors.text,
                    fontSize: 17,
                    fontWeight: FontWeight.w700,
                  ),
                ),
                const Spacer(),
                Container(
                  width: 34,
                  height: 34,
                  decoration: BoxDecoration(
                    color: _hsv.toColor(),
                    shape: BoxShape.circle,
                    border: Border.all(color: AppColors.border),
                  ),
                ),
                const SizedBox(width: 10),
                Text(
                  _hex,
                  style: const TextStyle(
                    color: AppColors.textMuted,
                    fontSize: 12,
                  ),
                ),
              ],
            ),
            const SizedBox(height: 14),
            _buildSaturationValue(),
            const SizedBox(height: 14),
            _buildHueSlider(),
            const SizedBox(height: 16),
            Row(
              children: <Widget>[
                const SizedBox(
                  width: 62,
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
                    value: widget.controller.brushOpacity,
                    onChanged: widget.controller.setBrushOpacity,
                  ),
                ),
                SizedBox(
                  width: 38,
                  child: Text(
                    '${(widget.controller.brushOpacity * 100).round()}%',
                    style: const TextStyle(
                      color: AppColors.text,
                      fontSize: 12,
                    ),
                  ),
                ),
              ],
            ),
            const SizedBox(height: 6),
            const Text(
              'Palette',
              style: TextStyle(
                color: AppColors.textMuted,
                fontSize: 12,
                fontWeight: FontWeight.w600,
              ),
            ),
            const SizedBox(height: 10),
            Wrap(
              spacing: 10,
              runSpacing: 10,
              children: <Widget>[
                for (final Color color in _palette)
                  GestureDetector(
                    onTap: () {
                      setState(() {
                        _hsv = HSVColor.fromColor(color);
                      });
                      widget.controller.setColor(color);
                    },
                    child: Container(
                      width: 34,
                      height: 34,
                      decoration: BoxDecoration(
                        color: color,
                        shape: BoxShape.circle,
                        border: Border.all(
                          color: _hsv.toColor().toARGB32() == color.toARGB32()
                              ? AppColors.accent
                              : AppColors.border,
                          width: 2,
                        ),
                      ),
                    ),
                  ),
              ],
            ),
            const SizedBox(height: 20),
            SizedBox(
              width: double.infinity,
              child: FilledButton(
                onPressed: () => Navigator.pop(context),
                style: FilledButton.styleFrom(
                  backgroundColor: AppColors.accent,
                  foregroundColor: Colors.white,
                  padding: const EdgeInsets.symmetric(vertical: 14),
                ),
                child: const Text('Done'),
              ),
            ),
          ],
        ),
      ),
    );
  }

  Widget _buildSaturationValue() {
    const double height = 170;
    return LayoutBuilder(
      builder: (BuildContext context, BoxConstraints constraints) {
        final double width = constraints.maxWidth;
        void handle(Offset local) {
          final double saturation = (local.dx / width).clamp(0.0, 1.0);
          final double value = (1 - local.dy / height).clamp(0.0, 1.0);
          _update(_hsv.withSaturation(saturation).withValue(value));
        }

        return GestureDetector(
          onPanDown: (DragDownDetails details) => handle(details.localPosition),
          onPanUpdate: (DragUpdateDetails details) =>
              handle(details.localPosition),
          child: SizedBox(
            height: height,
            child: Stack(
              children: <Widget>[
                Positioned.fill(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      borderRadius: BorderRadius.circular(12),
                      gradient: LinearGradient(
                        colors: <Color>[
                          Colors.white,
                          HSVColor.fromAHSV(1, _hsv.hue, 1, 1).toColor(),
                        ],
                      ),
                    ),
                  ),
                ),
                Positioned.fill(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      borderRadius: BorderRadius.circular(12),
                      gradient: const LinearGradient(
                        begin: Alignment.topCenter,
                        end: Alignment.bottomCenter,
                        colors: <Color>[Colors.transparent, Colors.black],
                      ),
                    ),
                  ),
                ),
                Positioned(
                  left: _hsv.saturation * width - 9,
                  top: (1 - _hsv.value) * height - 9,
                  child: Container(
                    width: 18,
                    height: 18,
                    decoration: BoxDecoration(
                      shape: BoxShape.circle,
                      color: _hsv.toColor(),
                      border: Border.all(color: Colors.white, width: 2),
                      boxShadow: const <BoxShadow>[
                        BoxShadow(color: Colors.black45, blurRadius: 4),
                      ],
                    ),
                  ),
                ),
              ],
            ),
          ),
        );
      },
    );
  }

  Widget _buildHueSlider() {
    return LayoutBuilder(
      builder: (BuildContext context, BoxConstraints constraints) {
        final double width = constraints.maxWidth;
        void handle(Offset local) {
          final double hue = (local.dx / width).clamp(0.0, 1.0) * 360;
          _update(_hsv.withHue(hue));
        }

        return GestureDetector(
          onPanDown: (DragDownDetails details) => handle(details.localPosition),
          onPanUpdate: (DragUpdateDetails details) =>
              handle(details.localPosition),
          child: SizedBox(
            height: 26,
            child: Stack(
              children: <Widget>[
                Positioned.fill(
                  child: DecoratedBox(
                    decoration: BoxDecoration(
                      borderRadius: BorderRadius.circular(13),
                      gradient: LinearGradient(
                        colors: <Color>[
                          for (int i = 0; i <= 6; i++)
                            HSVColor.fromAHSV(1, (i * 60) % 360, 1, 1)
                                .toColor(),
                        ],
                      ),
                    ),
                  ),
                ),
                Positioned(
                  left: (_hsv.hue / 360) * width - 3,
                  top: 0,
                  child: Container(
                    width: 6,
                    height: 26,
                    decoration: BoxDecoration(
                      color: Colors.white,
                      borderRadius: BorderRadius.circular(3),
                      boxShadow: const <BoxShadow>[
                        BoxShadow(color: Colors.black54, blurRadius: 3),
                      ],
                    ),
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
