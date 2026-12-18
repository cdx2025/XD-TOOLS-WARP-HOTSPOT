import 'package:flutter/material.dart';
import 'package:lucide_icons_flutter/lucide_icons.dart';

import '../services/engine_client.dart';
import 'common.dart';

class HotspotCard extends StatelessWidget {
  const HotspotCard({
    super.key,
    required this.stringsGet,
    required this.status,
    required this.busy,
    required this.onModeChanged,
    required this.onStart,
    required this.onStop,
    required this.onRefresh,
    required this.onOpenSettings,
  });

  final String Function(String) stringsGet;
  final HotspotStatus status;
  final bool busy;
  final ValueChanged<String> onModeChanged;
  final VoidCallback onStart;
  final VoidCallback onStop;
  final VoidCallback onRefresh;
  final VoidCallback onOpenSettings;

  @override
  Widget build(BuildContext context) {
    final warn = status.warning;
    final err = status.error;
    return Panel(
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(children: [
            const Icon(LucideIcons.radio, size: 18),
            const SizedBox(width: 8),
            Expanded(child: Text(stringsGet('hotspot_title'), style: Theme.of(context).textTheme.titleMedium)),
            IconButton(onPressed: busy ? null : onRefresh, icon: const Icon(LucideIcons.refreshCw, size: 18), tooltip: stringsGet('refresh')),
          ]),
          const SizedBox(height: 4),
          Text(stringsGet('hotspot_subtitle'), style: Theme.of(context).textTheme.bodySmall),
          const SizedBox(height: 12),
          Wrap(spacing: 8, runSpacing: 8, children: [
            ChoiceChip(
              label: Text(stringsGet('hotspot_mode_root')),
              selected: status.mode == 'root',
              onSelected: busy ? null : (_) => onModeChanged('root'),
            ),
            ChoiceChip(
              label: Text(stringsGet('hotspot_mode_non_root')),
              selected: status.mode == 'non_root',
              onSelected: busy ? null : (_) => onModeChanged('non_root'),
            ),
          ]),
          const SizedBox(height: 12),
          Wrap(spacing: 12, runSpacing: 8, children: [
            _kv(context, stringsGet('hotspot_root_status'), status.rootAvailable ? stringsGet('hotspot_root_available') : stringsGet('hotspot_root_unavailable')),
            _kv(context, stringsGet('hotspot_hotspot_status'), status.running ? stringsGet('hotspot_running') : stringsGet('hotspot_not_running')),
            _kv(context, stringsGet('hotspot_clients'), '${status.connectedClients}'),
            _kv(context, stringsGet('hotspot_traffic_vpn'), status.trafficViaVpn ? 'ON' : 'OFF'),
            _kv(context, stringsGet('hotspot_vpn_interface'), status.vpnInterface ?? '-'),
            _kv(context, stringsGet('hotspot_upstream_interface'), status.upstreamInterface ?? '-'),
          ]),
          if (status.hotspotInterfaces.isNotEmpty) ...[
            const SizedBox(height: 8),
            _kv(context, stringsGet('hotspot_downstream_interfaces'), status.hotspotInterfaces.join(', ')),
          ],
          const SizedBox(height: 10),
          if (warn != null && warn.isNotEmpty)
            Container(
              width: double.infinity,
              padding: const EdgeInsets.all(10),
              decoration: BoxDecoration(color: Theme.of(context).colorScheme.surfaceContainerHighest, borderRadius: BorderRadius.circular(10)),
              child: Text(warn, style: Theme.of(context).textTheme.bodySmall),
            ),
          if (err != null && err.isNotEmpty) ...[
            const SizedBox(height: 8),
            Text(err, style: TextStyle(color: Theme.of(context).colorScheme.error, fontSize: 12)),
          ],
          const SizedBox(height: 12),
          Wrap(spacing: 8, runSpacing: 8, children: [
            FilledButton.icon(
              onPressed: busy || status.running ? null : onStart,
              icon: const Icon(LucideIcons.play, size: 16),
              label: Text(stringsGet('hotspot_start')),
            ),
            OutlinedButton.icon(
              onPressed: busy || !status.running ? null : onStop,
              icon: const Icon(LucideIcons.square, size: 16),
              label: Text(stringsGet('hotspot_stop')),
            ),
            TextButton.icon(
              onPressed: busy ? null : onOpenSettings,
              icon: const Icon(LucideIcons.settings2, size: 16),
              label: Text(stringsGet('hotspot_open_settings')),
            ),
          ]),
        ],
      ),
    );
  }

  Widget _kv(BuildContext context, String k, String v) {
    return SizedBox(
      width: 220,
      child: Column(crossAxisAlignment: CrossAxisAlignment.start, children: [
        Text(k, style: Theme.of(context).textTheme.labelSmall),
        const SizedBox(height: 2),
        Text(v, style: Theme.of(context).textTheme.bodyMedium),
      ]),
    );
  }
}
