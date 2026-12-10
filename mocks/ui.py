"""
Utilidades de renderizado HTML común para el panel de control web de carga-mocks.
Provee navegación entre /, /balanza, /tracking y /pdi.
"""

import html


def render_page(title: str, active_nav: str, body_html: str, global_outage: bool = False) -> bytes:
    """Envuelve el contenido de cada módulo en un layout HTML común con navegación."""
    nav_items = [
        ("/", "Dashboard", "home"),
        ("/balanza", "Balanzas (SCALE)", "balanza"),
        ("/tracking", "Tracking GPS", "tracking"),
        ("/pdi", "PDI / DNIC (SOAP)", "pdi"),
    ]
    nav_links = []
    for href, label, key in nav_items:
        cls = "nav-link active" if key == active_nav else "nav-link"
        nav_links.append(f'<a class="{cls}" href="{href}">{html.escape(label)}</a>')

    outage_banner = ""
    if global_outage:
        outage_banner = """
        <div class="alert alert-danger">
            <strong>CAÍDA GLOBAL SIMULADA ACTIVA:</strong> Todos los endpoints están respondiendo
            <code>503 Service Unavailable</code>. Podés desactivarla desde el botón superior.
        </div>
        """

    outage_btn_label = "Desactivar caída global" if global_outage else "Simular caída global (503)"
    outage_btn_cls = "btn btn-success" if global_outage else "btn btn-danger"

    doc = f"""<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="utf-8">
  <meta name="viewport" content="width=device-width, initial-scale=1">
  <title>{html.escape(title)} · carga-mocks</title>
  <style>
    :root {{
      --bg: #f4f6f9;
      --surface: #ffffff;
      --border: #dce2ec;
      --text: #1c273c;
      --muted: #5a6882;
      --primary: #0f4c81;
      --primary-hover: #09355c;
      --danger: #c92a2a;
      --success: #2b8a3e;
      --warning: #e67700;
    }}
    * {{ box-sizing: border-box; }}
    body {{
      margin: 0;
      font-family: system-ui, -apple-system, "Segoe UI", Roboto, sans-serif;
      background: var(--bg);
      color: var(--text);
      line-height: 1.45;
    }}
    header {{
      background: #0b2545;
      color: #fff;
      padding: 0.85rem 1.5rem;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      justify-content: space-between;
      gap: 1rem;
    }}
    .brand {{
      display: flex;
      align-items: center;
      gap: 0.65rem;
      font-weight: 700;
      font-size: 1.1rem;
      color: #fff;
      text-decoration: none;
    }}
    .brand-badge {{
      background: #134074;
      border: 1px solid #8da9c4;
      padding: 0.2rem 0.5rem;
      border-radius: 6px;
      font-family: monospace;
      font-size: 0.9rem;
    }}
    nav {{
      display: flex;
      gap: 0.4rem;
      flex-wrap: wrap;
    }}
    .nav-link {{
      color: #dbe4ee;
      text-decoration: none;
      padding: 0.45rem 0.85rem;
      border-radius: 6px;
      font-size: 0.92rem;
      font-weight: 500;
    }}
    .nav-link:hover {{
      background: rgba(255, 255, 255, 0.12);
      color: #fff;
    }}
    .nav-link.active {{
      background: #1d63b8;
      color: #fff;
    }}
    main {{
      max-width: 1120px;
      margin: 1.5rem auto;
      padding: 0 1.25rem 3rem;
    }}
    .grid {{
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(310px, 1fr));
      gap: 1.25rem;
      margin-bottom: 1.25rem;
    }}
    .card {{
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 10px;
      padding: 1.25rem;
      box-shadow: 0 1px 3px rgba(0, 0, 0, 0.04);
      margin-bottom: 1.25rem;
    }}
    .card h2, .card h3 {{
      margin-top: 0;
      margin-bottom: 0.65rem;
    }}
    .muted {{
      color: var(--muted);
      font-size: 0.92rem;
    }}
    .badge {{
      display: inline-block;
      padding: 0.2rem 0.55rem;
      border-radius: 999px;
      font-size: 0.78rem;
      font-weight: 600;
    }}
    .badge-up {{ background: #d3f9d8; color: #1b5e20; }}
    .badge-down {{ background: #ffe3e3; color: #a51111; }}
    .badge-warn {{ background: #fff3bf; color: #8a5300; }}
    .form-row {{
      display: grid;
      grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
      gap: 0.85rem;
      margin-bottom: 0.85rem;
    }}
    label {{
      display: block;
      font-size: 0.85rem;
      font-weight: 600;
      margin-bottom: 0.25rem;
    }}
    input[type="text"], input[type="number"], input[type="date"], select, textarea {{
      width: 100%;
      padding: 0.5rem 0.65rem;
      border: 1px solid var(--border);
      border-radius: 6px;
      font-size: 0.92rem;
      font-family: inherit;
    }}
    .btn {{
      display: inline-block;
      padding: 0.5rem 0.95rem;
      border-radius: 6px;
      border: none;
      font-size: 0.9rem;
      font-weight: 600;
      cursor: pointer;
      text-decoration: none;
      background: var(--primary);
      color: #fff;
    }}
    .btn:hover {{ background: var(--primary-hover); }}
    .btn-danger {{ background: var(--danger); }}
    .btn-danger:hover {{ background: #a61e1e; }}
    .btn-success {{ background: var(--success); }}
    .btn-success:hover {{ background: #237032; }}
    .btn-secondary {{
      background: #e9ecef;
      color: #1c273c;
    }}
    .btn-secondary:hover {{ background: #dde2e6; }}
    table {{
      width: 100%;
      border-collapse: collapse;
      font-size: 0.9rem;
    }}
    th, td {{
      text-align: left;
      padding: 0.55rem 0.65rem;
      border-bottom: 1px solid var(--border);
    }}
    th {{
      background: #f8f9fa;
      font-weight: 600;
    }}
    pre {{
      background: #141b2d;
      color: #e2e8f0;
      padding: 0.85rem;
      border-radius: 8px;
      overflow-x: auto;
      font-size: 0.83rem;
      margin: 0.5rem 0;
    }}
    code {{
      background: #eef2f7;
      padding: 0.1rem 0.35rem;
      border-radius: 4px;
      font-size: 0.86rem;
    }}
    pre code {{
      background: none;
      padding: 0;
      color: inherit;
    }}
    .alert {{
      padding: 0.85rem 1rem;
      border-radius: 8px;
      margin-bottom: 1rem;
      font-size: 0.92rem;
    }}
    .alert-danger {{
      background: #ffe3e3;
      border: 1px solid #ffa8a8;
      color: #961313;
    }}
    .actions-bar {{
      display: flex;
      gap: 0.6rem;
      flex-wrap: wrap;
      align-items: center;
    }}
  </style>
</head>
<body>
  <header>
    <a class="brand" href="/">
      <span class="brand-badge">carga-mocks :8081</span>
      <span>Simulador de Nodos Periféricos y PDI</span>
    </a>
    <nav>
      {"".join(nav_links)}
    </nav>
    <form method="POST" action="/control/toggle-outage" style="margin:0;">
      <input type="hidden" name="redirect" value="{html.escape('/' if active_nav == 'home' else '/' + active_nav)}">
      <button type="submit" class="{outage_btn_cls}">{outage_btn_label}</button>
    </form>
  </header>
  <main>
    {outage_banner}
    {body_html}
  </main>
</body>
</html>"""
    return doc.encode("utf-8")
