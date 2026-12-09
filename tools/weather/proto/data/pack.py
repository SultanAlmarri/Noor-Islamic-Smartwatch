# Packs the fetched JSON files into data.js, loaded with a plain <script> tag so the page is built before any screenshot.
import json, pathlib
d = pathlib.Path(__file__).parent
out = {n: json.loads((d / f'{n}.json').read_text(encoding='utf-8')) for n in ['forecast', 'air', 'marine', 'models', 'sun', 'ensemble', 'yesterday']}
(d / 'data.js').write_text('window.DATA = ' + json.dumps(out, separators=(',', ':')) + ';\n', encoding='utf-8')
print('data.js', (d / 'data.js').stat().st_size)
