#!/usr/bin/env python3
"""
Deterministic 2-pass technical PDF generator for Store Platform.
Outputs:
  - docs/doc-tech.html
  - docs/doc-tech.pdf (A4, internal clickable TOC with exact page numbers + PDF Outlines)

Run via:
  uv run --with pypdf python3 docs/generate_tech_pdf.py
"""

from __future__ import annotations

import html
import re
import subprocess
import sys
from pathlib import Path
from typing import Dict, List, Tuple

from pypdf import PdfReader, PdfWriter

DOCS_DIR = Path(__file__).resolve().parent
HTML_PATH = DOCS_DIR / "doc-tech.html"
RAW_PDF_PATH = DOCS_DIR / ".doc-tech.raw.pdf"
FINAL_PDF_PATH = DOCS_DIR / "doc-tech.pdf"
CHROME_BIN = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"

# Hierarchical TOC definition: (id, number_and_title, level, search_marker)
# level 1 = main section (h2), level 2 = subsection (h3)
TOC_ENTRIES: List[Tuple[str, str, int]] = [
    ("sec-1", "1. Resumen del Proyecto y Arquitectura Global", 1),
    ("sec-1-1", "1.1 Principios Arquitectónicos y Separación Multirepo", 2),
    ("sec-1-2", "1.2 Diagrama de Arquitectura Global", 2),
    ("sec-1-3", "1.3 Matriz de Responsabilidades por Repositorio", 2),
    ("sec-2", "2. Estructura de Carpetas del Proyecto (Folder Tree)", 1),
    ("sec-2-1", "2.1 Repositorio store-specs (Gobierno OpenSpec, Contratos y Docs)", 2),
    ("sec-2-2", "2.2 Repositorio store-product (Catálogo de Productos — Spring Boot)", 2),
    ("sec-2-3", "2.3 Repositorio store-stock (Inventario Asíncrono — Spring Boot + Kafka)", 2),
    ("sec-2-4", "2.4 Repositorio store-portal (Portal Web Operador — React 19 + Vite)", 2),
    ("sec-3", "3. Gobernanza Spec-Driven y Flujo Agéntico (OpenSpec)", 1),
    ("sec-3-1", "3.1 Store Centralizado vs. Repositorios Spec-Free", 2),
    ("sec-3-2", "3.2 Ciclo de Vida Agéntico de Cambios", 2),
    ("sec-3-3", "3.3 Especificaciones Maestras y Cambios Archivados", 2),
    ("sec-4", "4. Contratos, Persistencia y Diseño de Microservicios Backend", 1),
    ("sec-4-1", "4.1 Contrato OpenAPI y Diseño de store-product (:8080)", 2),
    ("sec-4-2", "4.2 Contrato OpenAPI y Diseño de store-stock (:8081)", 2),
    ("sec-4-3", "4.3 Esquema Relacional PostgreSQL 16 y Migraciones Flyway", 2),
    ("sec-4-4", "4.4 Errores RFC 9457 (ProblemDetail), MapStruct y Observabilidad", 2),
    ("sec-5", "5. Flujo Asíncrono de Stock con Kafka KRaft y Escalado por Perfiles", 1),
    ("sec-5-1", "5.1 Diagrama de Flujo End-to-End (API → Kafka → Worker → PostgreSQL)", 2),
    ("sec-5-2", "5.2 Semántica de Negocio, Idempotencia y Dead-Letter Topic (DLT)", 2),
    ("sec-5-3", "5.3 Escalado Independiente de Perfiles (api, worker y modo combinado)", 2),
    ("sec-6", "6. Aplicación Frontend (store-portal)", 1),
    ("sec-6-1", "6.1 Generación de Tipos desde OpenAPI y Proxy Vite", 2),
    ("sec-6-2", "6.2 Módulos UI, Polling Asíncrono y Renderizado de Errores", 2),
    ("sec-7", "7. Stack Tecnológico y Matriz Completa de Dependencias", 1),
    ("sec-7-1", "7.1 Dependencias Backend (store-product y store-stock)", 2),
    ("sec-7-2", "7.2 Dependencias Frontend (store-portal)", 2),
    ("sec-7-3", "7.3 Infraestructura Local, Contenedores y Calidad Verificada", 2),
    ("sec-8", "8. Guía de Arranque Local, Swagger/AsyncAPI UI y Pruebas", 1),
    ("sec-8-1", "8.1 Prerrequisitos y Arranque de Infraestructura (Docker Compose)", 2),
    ("sec-8-2", "8.2 Arranque de Microservicios y Portal Web", 2),
    ("sec-8-3", "8.3 Acceso a Swagger UI, AsyncAPI UI, Actuator y cURL", 2),
    ("sec-8-4", "8.4 Ejecución de Suites Automatizadas y Regeneración del PDF", 2),
]

CSS = """
@page {
  size: A4;
  margin: 16mm 14mm 18mm 14mm;
  @bottom-left {
    content: "Store Platform — Documentación Técnica de Arquitectura";
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Inter, Roboto, Helvetica, Arial, sans-serif;
    font-size: 8pt;
    color: #64748b;
    border-top: 0.5pt solid #cbd5e1;
    padding-top: 4pt;
    width: 100%;
  }
  @bottom-right {
    content: "Página " counter(page);
    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Inter, Roboto, Helvetica, Arial, sans-serif;
    font-size: 8pt;
    color: #64748b;
    border-top: 0.5pt solid #cbd5e1;
    padding-top: 4pt;
    white-space: nowrap;
  }
}

* {
  box-sizing: border-box;
}

body {
  font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Inter, Roboto, Helvetica, Arial, sans-serif;
  font-size: 9.2pt;
  line-height: 1.5;
  color: #1e293b;
  margin: 0;
  padding: 0;
}

.page-break {
  page-break-before: always;
  break-before: page;
}

/* Cover Page */
.cover {
  padding-top: 22mm;
}

.pill-badge {
  display: inline-block;
  background: #e0f2fe;
  color: #0369a1;
  font-size: 8pt;
  font-weight: 700;
  letter-spacing: 0.08em;
  text-transform: uppercase;
  padding: 5pt 12pt;
  border-radius: 999px;
  margin-bottom: 14pt;
}

.cover-title {
  font-size: 27pt;
  font-weight: 800;
  color: #0f172a;
  line-height: 1.15;
  margin: 0 0 10pt 0;
  letter-spacing: -0.02em;
}

.cover-title .accent {
  color: #2563eb;
}

.cover-subtitle {
  font-size: 11.5pt;
  color: #475569;
  line-height: 1.5;
  margin: 0 0 20pt 0;
}

.exec-box {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-left: 4px solid #2563eb;
  border-radius: 8px;
  padding: 14pt 16pt;
  margin-bottom: 24pt;
}

.exec-box-title {
  font-size: 8pt;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: #1e3a8a;
  margin: 0 0 6pt 0;
}

.exec-box p {
  margin: 0 0 8pt 0;
  font-size: 9.2pt;
  color: #334155;
}

.exec-box p:last-child {
  margin-bottom: 0;
}

.meta-divider {
  border: none;
  border-top: 1px solid #e2e8f0;
  margin: 0 0 18pt 0;
}

.meta-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14pt 24pt;
}

.meta-label {
  font-size: 7.5pt;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
  color: #64748b;
  margin-bottom: 3pt;
}

.meta-value {
  font-size: 9pt;
  font-weight: 600;
  color: #0f172a;
}

/* TOC Card */
.toc-card {
  background: #f8fafc;
  border: 1px solid #e2e8f0;
  border-radius: 10px;
  padding: 18pt 20pt;
}

.toc-title {
  font-size: 15pt;
  font-weight: 800;
  color: #0f172a;
  margin: 0 0 12pt 0;
}

.toc-list {
  list-style: none;
  padding: 0;
  margin: 0;
}

.toc-item-l1 {
  margin-top: 7pt;
  margin-bottom: 2pt;
}

.toc-item-l2 {
  margin-left: 14pt;
  margin-bottom: 1.5pt;
}

.toc-link {
  display: flex;
  align-items: baseline;
  text-decoration: none;
  color: inherit;
}

.toc-item-l1 .toc-text {
  font-size: 9.3pt;
  font-weight: 700;
  color: #1e3a8a;
}

.toc-item-l2 .toc-text {
  font-size: 8.6pt;
  font-weight: 400;
  color: #334155;
}

.toc-dots {
  flex: 1;
  border-bottom: 1px dotted #cbd5e1;
  margin: 0 6pt;
  position: relative;
  top: -2pt;
}

.toc-page {
  font-size: 8.5pt;
  font-weight: 600;
  color: #475569;
  font-variant-numeric: tabular-nums;
  min-width: 18pt;
  text-align: right;
}

.toc-item-l1 .toc-page {
  color: #1e3a8a;
  font-weight: 700;
}

.toc-note {
  margin-top: 14pt;
  padding-top: 10pt;
  border-top: 1px solid #e2e8f0;
  font-size: 8.2pt;
  color: #64748b;
}

/* Section Banner */
.section-banner {
  background: linear-gradient(135deg, #0f1f44 0%, #1e3a8a 100%);
  color: #ffffff;
  border-radius: 10px;
  padding: 13pt 16pt;
  margin: 0 0 14pt 0;
  page-break-after: avoid;
  break-after: avoid;
}

.section-banner h2 {
  font-size: 14.5pt;
  font-weight: 800;
  margin: 0 0 3pt 0;
  color: #ffffff;
  letter-spacing: -0.01em;
}

.section-banner p {
  font-size: 8.6pt;
  margin: 0;
  color: #bfdbfe;
  line-height: 1.4;
}

/* Subheadings */
h3 {
  font-size: 11pt;
  font-weight: 700;
  color: #1e3a8a;
  margin: 14pt 0 6pt 0;
  page-break-after: avoid;
  break-after: avoid;
}

p {
  margin: 0 0 7pt 0;
}

ul, ol {
  margin: 4pt 0 8pt 0;
  padding-left: 16pt;
}

li {
  margin-bottom: 4pt;
}

code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 8.2pt;
  background: #f1f5f9;
  color: #0f172a;
  padding: 1pt 3.5pt;
  border-radius: 3px;
}

.section-banner code,
th code {
  background: rgba(255, 255, 255, 0.16);
  color: #ffffff;
}

/* Dark Code / Tree Blocks */
pre.code-block {
  background: #0f172a;
  color: #e2e8f0;
  border-left: 4px solid #2563eb;
  border-radius: 8px;
  padding: 9pt 11pt;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 6.9pt;
  line-height: 1.44;
  overflow-x: hidden;
  white-space: pre-wrap;
  word-break: break-word;
  margin: 6pt 0 10pt 0;
  page-break-inside: avoid;
  break-inside: avoid;
}

pre.code-block code {
  background: transparent;
  color: inherit;
  padding: 0;
  font-size: inherit;
}

.cm { color: #7dd3fc; }
.kw { color: #93c5fd; font-weight: 600; }

/* Tables */
table {
  width: 100%;
  border-collapse: collapse;
  margin: 6pt 0 12pt 0;
  font-size: 8.3pt;
}

thead {
  display: table-header-group;
}

tr {
  page-break-inside: avoid;
  break-inside: avoid;
}

th {
  background: #0f172a;
  color: #ffffff;
  font-weight: 700;
  text-align: left;
  padding: 6.5pt 8pt;
  border: 1px solid #1e293b;
}

td {
  padding: 6pt 8pt;
  border: 1px solid #cbd5e1;
  vertical-align: top;
}

tbody tr:nth-child(even) {
  background: #f8fafc;
}

/* Callouts */
.callout-info {
  background: #f0f9ff;
  border-left: 4px solid #0284c7;
  border-radius: 6px;
  padding: 9pt 12pt;
  margin: 8pt 0 10pt 0;
  page-break-inside: avoid;
  break-inside: avoid;
}

.callout-info .callout-title {
  font-size: 8pt;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: #0369a1;
  margin-bottom: 3pt;
}

.callout-info p {
  margin: 0;
  font-size: 8.5pt;
  color: #0c4a6e;
}

.callout-warn {
  background: #fefce8;
  border-left: 4px solid #d97706;
  border-radius: 6px;
  padding: 9pt 12pt;
  margin: 8pt 0 10pt 0;
  page-break-inside: avoid;
  break-inside: avoid;
}

.callout-warn .callout-title {
  font-size: 8pt;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: #b45309;
  margin-bottom: 3pt;
}

.callout-warn p {
  margin: 0;
  font-size: 8.5pt;
  color: #78350f;
}

/* Figures & Diagrams */
.figure {
  margin: 8pt 0 12pt 0;
  page-break-inside: avoid;
  break-inside: avoid;
}

.figure-box {
  border: 1px solid #cbd5e1;
  border-radius: 10px;
  background: #ffffff;
  padding: 8pt;
}

.figure-caption {
  text-align: center;
  font-size: 8pt;
  font-style: italic;
  color: #64748b;
  margin-top: 5pt;
}

.badge-method {
  display: inline-block;
  font-family: ui-monospace, SFMono-Regular, Menlo, monospace;
  font-size: 7.5pt;
  font-weight: 700;
  padding: 1.5pt 5pt;
  border-radius: 4px;
}

.m-get { background: #dbeafe; color: #1d4ed8; }
.m-post { background: #dcfce7; color: #15803d; }
.m-put { background: #fef3c7; color: #b45309; }
.m-del { background: #fee2e2; color: #b91c1c; }
"""


def build_toc_html(page_map: Dict[str, int]) -> str:
    items = []
    for sec_id, title, level in TOC_ENTRIES:
        cls = "toc-item-l1" if level == 1 else "toc-item-l2"
        page_num = str(page_map.get(sec_id, "—"))
        items.append(
            f'<li class="{cls}">'
            f'<a class="toc-link" href="#{sec_id}">'
            f'<span class="toc-text">{html.escape(title)}</span>'
            f'<span class="toc-dots"></span>'
            f'<span class="toc-page">{page_num}</span>'
            f'</a></li>'
        )
    return "\n".join(items)


SVG_ARCH_GLOBAL = """
<svg viewBox="0 0 820 380" xmlns="http://www.w3.org/2000/svg" style="width:100%;height:auto;display:block;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;">
  <defs>
    <marker id="arrow" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#2563eb"/>
    </marker>
    <marker id="arrow-green" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#059669"/>
    </marker>
  </defs>

  <!-- Top Governance Banner -->
  <rect x="12" y="10" width="796" height="46" rx="8" fill="#0f172a"/>
  <text x="26" y="29" fill="#ffffff" font-size="11.5" font-weight="700">store-specs — Fuente Única de Verdad (OpenSpec + OpenAPI 3.0.3 + AsyncAPI 2.6.0)</text>
  <text x="26" y="45" fill="#93c5fd" font-size="9.5">contracts/product/openapi.yaml  |  contracts/stock/openapi.yaml &amp; asyncapi.yaml  |  openspec/specs/ (5)  |  .agents/  |  docs/</text>

  <!-- Frontend Column -->
  <rect x="12" y="72" width="190" height="218" rx="8" fill="#f0f9ff" stroke="#38bdf8" stroke-width="1.5"/>
  <rect x="12" y="72" width="190" height="26" rx="8" fill="#0284c7"/>
  <text x="107" y="89" text-anchor="middle" fill="#ffffff" font-size="10.5" font-weight="700">store-portal (:5173)</text>
  <rect x="22" y="108" width="170" height="106" rx="6" fill="#ffffff" stroke="#bae6fd"/>
  <text x="32" y="125" fill="#0f172a" font-size="10" font-weight="700">React 19 + TypeScript 5.7</text>
  <text x="32" y="142" fill="#334155" font-size="9">• Vite 6 + Tailwind CSS v4</text>
  <text x="32" y="157" fill="#334155" font-size="9">• Tipos openapi-typescript</text>
  <text x="32" y="172" fill="#334155" font-size="9">• CRUD Productos síncrono</text>
  <text x="32" y="187" fill="#334155" font-size="9">• Stock + Polling operaciones</text>
  <text x="32" y="202" fill="#334155" font-size="9">• Parser RFC 9457</text>
  <rect x="22" y="224" width="170" height="54" rx="6" fill="#0f172a"/>
  <text x="107" y="242" text-anchor="middle" fill="#38bdf8" font-size="9.5" font-weight="700">Vite Dev Proxy</text>
  <text x="107" y="257" text-anchor="middle" fill="#e2e8f0" font-size="8.5">/api/v1/products → :8080</text>
  <text x="107" y="270" text-anchor="middle" fill="#e2e8f0" font-size="8.5">/api/v1/stock → :8081</text>

  <!-- Backend Column: store-product -->
  <rect x="224" y="72" width="265" height="102" rx="8" fill="#eff6ff" stroke="#2563eb" stroke-width="1.5"/>
  <rect x="224" y="72" width="265" height="26" rx="8" fill="#1e3a8a"/>
  <text x="356" y="89" text-anchor="middle" fill="#ffffff" font-size="10" font-weight="700">store-product (:8080) — Spring Boot 3.4.5</text>
  <text x="234" y="114" fill="#0f172a" font-size="9" font-weight="700">API REST Síncrona (/api/v1/products)</text>
  <text x="234" y="129" fill="#334155" font-size="8.1">• OpenAPI Generator (interfaceOnly) + MapStruct + Lombok</text>
  <text x="234" y="143" fill="#334155" font-size="8.1">• Soft delete (active=false), reactivación y código único</text>
  <text x="234" y="157" fill="#334155" font-size="8.1">• Swagger UI (/swagger-ui.html) + Actuator (/actuator/health)</text>

  <!-- Backend Column: store-stock -->
  <rect x="224" y="188" width="265" height="102" rx="8" fill="#ecfdf5" stroke="#059669" stroke-width="1.5"/>
  <rect x="224" y="188" width="265" height="26" rx="8" fill="#065f46"/>
  <text x="356" y="205" text-anchor="middle" fill="#ffffff" font-size="10" font-weight="700">store-stock (:8081) — Perfiles api &amp; worker</text>
  <text x="234" y="230" fill="#0f172a" font-size="8.8" font-weight="700">API (202 Accepted) + Worker (store-stock-workers)</text>
  <text x="234" y="245" fill="#334155" font-size="8.1">• POST /add y /remove → PENDING + Kafka (key=productId)</text>
  <text x="234" y="259" fill="#334155" font-size="8.1">• GET /stock enriquecido vía RestClient → store-product</text>
  <text x="234" y="273" fill="#334155" font-size="8.1">• Swagger UI + AsyncAPI UI (/asyncapi-ui.html) + Actuator</text>

  <!-- Data & Messaging Column -->
  <rect x="512" y="72" width="296" height="218" rx="8" fill="#f8fafc" stroke="#94a3b8" stroke-width="1.5"/>
  <rect x="512" y="72" width="296" height="26" rx="8" fill="#334155"/>
  <text x="660" y="89" text-anchor="middle" fill="#ffffff" font-size="10.5" font-weight="700">Persistencia y Mensajería (Docker Compose)</text>

  <rect x="524" y="108" width="272" height="50" rx="6" fill="#ffffff" stroke="#cbd5e1"/>
  <text x="534" y="124" fill="#0f172a" font-size="9.5" font-weight="700">PostgreSQL 16 — store_product (:5432)</text>
  <text x="534" y="139" fill="#475569" font-size="8.6">Tabla products (Flyway V1, UNIQUE code, active default true)</text>

  <rect x="524" y="166" width="272" height="54" rx="6" fill="#ffffff" stroke="#cbd5e1"/>
  <text x="534" y="182" fill="#0f172a" font-size="9.5" font-weight="700">PostgreSQL 16 — store_stock (:5433)</text>
  <text x="534" y="197" fill="#475569" font-size="8.6">stock_lines (UNIQUE NULLS NOT DISTINCT, NUMERIC 18,4)</text>
  <text x="534" y="210" fill="#475569" font-size="8.6">stock_operations (UUID, PENDING / COMPLETED / FAILED)</text>

  <rect x="524" y="228" width="272" height="52" rx="6" fill="#fffbeb" stroke="#f59e0b"/>
  <text x="534" y="244" fill="#92400e" font-size="9.5" font-weight="700">Apache Kafka 3.9 KRaft (:9092)</text>
  <text x="534" y="259" fill="#78350f" font-size="8.6">Topic stock.movements (key=productId) + stock.movements.dlt</text>
  <text x="534" y="272" fill="#78350f" font-size="8.6">Sin ZooKeeper • Reintentos técnicos + enrutado DLT</text>

  <!-- Bottom Cross-Cutting Bar -->
  <rect x="12" y="304" width="796" height="64" rx="8" fill="#f8fafc" stroke="#cbd5e1"/>
  <text x="410" y="322" text-anchor="middle" fill="#1e3a8a" font-size="10" font-weight="700">Estándares Transversales de Plataforma (store-specs/openspec/config.yaml)</text>
  <rect x="24" y="330" width="244" height="28" rx="5" fill="#eff6ff" stroke="#93c5fd"/>
  <text x="146" y="348" text-anchor="middle" fill="#1e3a8a" font-size="8.6" font-weight="600">RFC 9457 ProblemDetail (400 / 404 / 409 / 503)</text>
  <rect x="284" y="330" width="252" height="28" rx="5" fill="#ecfdf5" stroke="#6ee7b7"/>
  <text x="410" y="348" text-anchor="middle" fill="#065f46" font-size="8.4" font-weight="600">Actuator Probes + Swagger UI + AsyncAPI UI</text>
  <rect x="552" y="330" width="244" height="28" rx="5" fill="#f0f9ff" stroke="#7dd3fc"/>
  <text x="674" y="348" text-anchor="middle" fill="#0369a1" font-size="8.6" font-weight="600">Testcontainers PG 16 + Kafka + WireMock + Vitest</text>

  <!-- Arrows -->
  <line x1="202" y1="130" x2="222" y2="130" stroke="#2563eb" stroke-width="1.8" marker-end="url(#arrow)"/>
  <line x1="202" y1="240" x2="222" y2="240" stroke="#059669" stroke-width="1.8" marker-end="url(#arrow-green)"/>
  <line x1="356" y1="188" x2="356" y2="176" stroke="#2563eb" stroke-width="1.5" stroke-dasharray="3,2" marker-end="url(#arrow)"/>
  <line x1="489" y1="130" x2="522" y2="130" stroke="#2563eb" stroke-width="1.8" marker-end="url(#arrow)"/>
  <line x1="489" y1="215" x2="522" y2="195" stroke="#059669" stroke-width="1.8" marker-end="url(#arrow-green)"/>
  <line x1="489" y1="254" x2="522" y2="254" stroke="#059669" stroke-width="1.8" marker-end="url(#arrow-green)"/>
</svg>
"""

SVG_OPENSPEC_FLOW = """
<svg viewBox="0 0 820 132" xmlns="http://www.w3.org/2000/svg" style="width:100%;height:auto;display:block;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;">
  <defs>
    <marker id="arr-navy" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#1e3a8a"/>
    </marker>
  </defs>
  <rect x="8" y="8" width="184" height="114" rx="8" fill="#f0f9ff" stroke="#0284c7" stroke-width="1.5"/>
  <text x="100" y="28" text-anchor="middle" fill="#0369a1" font-size="10" font-weight="700">1. /opsx-explore</text>
  <text x="100" y="46" text-anchor="middle" fill="#334155" font-size="8.6">Investigar codebase y</text>
  <text x="100" y="60" text-anchor="middle" fill="#334155" font-size="8.6">evaluar trade-offs</text>
  <rect x="24" y="76" width="152" height="32" rx="5" fill="#e0f2fe"/>
  <text x="100" y="96" text-anchor="middle" fill="#0369a1" font-size="8.2" font-weight="600">Cero cambios en código</text>

  <line x1="194" y1="65" x2="212" y2="65" stroke="#1e3a8a" stroke-width="1.8" marker-end="url(#arr-navy)"/>

  <rect x="215" y="8" width="184" height="114" rx="8" fill="#eff6ff" stroke="#2563eb" stroke-width="1.5"/>
  <text x="307" y="28" text-anchor="middle" fill="#1e3a8a" font-size="10" font-weight="700">2. /opsx-propose</text>
  <text x="307" y="46" text-anchor="middle" fill="#334155" font-size="8.6">Generar artefactos:</text>
  <text x="307" y="60" text-anchor="middle" fill="#334155" font-size="8.6">proposal, specs, design, tasks</text>
  <rect x="231" y="76" width="152" height="32" rx="5" fill="#dbeafe"/>
  <text x="307" y="96" text-anchor="middle" fill="#1e3a8a" font-size="8.2" font-weight="600">Solo planificación en store</text>

  <line x1="401" y1="65" x2="419" y2="65" stroke="#1e3a8a" stroke-width="1.8" marker-end="url(#arr-navy)"/>

  <rect x="422" y="8" width="184" height="114" rx="8" fill="#ecfdf5" stroke="#059669" stroke-width="1.5"/>
  <text x="514" y="28" text-anchor="middle" fill="#065f46" font-size="10" font-weight="700">3. /opsx-apply</text>
  <text x="514" y="46" text-anchor="middle" fill="#334155" font-size="8.6">Ejecutar tasks.md por repo</text>
  <text x="514" y="60" text-anchor="middle" fill="#334155" font-size="8.6">([store-product/stock/portal])</text>
  <rect x="438" y="76" width="152" height="32" rx="5" fill="#d1fae5"/>
  <text x="514" y="96" text-anchor="middle" fill="#065f46" font-size="8.2" font-weight="600">Código + Suites en verde</text>

  <line x1="608" y1="65" x2="626" y2="65" stroke="#1e3a8a" stroke-width="1.8" marker-end="url(#arr-navy)"/>

  <rect x="629" y="8" width="184" height="114" rx="8" fill="#f8fafc" stroke="#334155" stroke-width="1.5"/>
  <text x="721" y="28" text-anchor="middle" fill="#0f172a" font-size="10" font-weight="700">4. /opsx-archive</text>
  <text x="721" y="46" text-anchor="middle" fill="#334155" font-size="8.6">Merge de delta specs a</text>
  <text x="721" y="60" text-anchor="middle" fill="#334155" font-size="8.6">openspec/specs/ + validate</text>
  <rect x="645" y="76" width="152" height="32" rx="5" fill="#e2e8f0"/>
  <text x="721" y="96" text-anchor="middle" fill="#0f172a" font-size="8.2" font-weight="600">Archivado YYYY-MM-DD-*</text>
</svg>
"""

SVG_STOCK_FLOW = """
<svg viewBox="0 0 820 220" xmlns="http://www.w3.org/2000/svg" style="width:100%;height:auto;display:block;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;">
  <defs>
    <marker id="arr-b" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#2563eb"/>
    </marker>
    <marker id="arr-g" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#059669"/>
    </marker>
    <marker id="arr-r" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="6" markerHeight="6" orient="auto">
      <path d="M 0 1 L 10 5 L 0 9 z" fill="#dc2626"/>
    </marker>
  </defs>

  <!-- Band A -->
  <rect x="8" y="8" width="804" height="24" rx="5" fill="#1e3a8a"/>
  <text x="20" y="24" fill="#ffffff" font-size="9.5" font-weight="700">Flujo Asíncrono de Movimientos de Stock (ADD / REMOVE → 202 Accepted → Kafka → Worker → Polling)</text>

  <!-- Step 1 -->
  <rect x="12" y="44" width="144" height="96" rx="7" fill="#eff6ff" stroke="#2563eb" stroke-width="1.3"/>
  <text x="84" y="62" text-anchor="middle" fill="#1e3a8a" font-size="9.2" font-weight="700">1. API (perfil api)</text>
  <text x="84" y="78" text-anchor="middle" fill="#334155" font-size="8.2">POST /api/v1/stock/add</text>
  <text x="84" y="91" text-anchor="middle" fill="#334155" font-size="8.2">o /remove (validación)</text>
  <text x="84" y="106" text-anchor="middle" fill="#0f172a" font-size="8.2" font-weight="600">Inserta PENDING (UUID)</text>
  <text x="84" y="122" text-anchor="middle" fill="#1d4ed8" font-size="8.3" font-weight="700">202 Accepted + Location</text>

  <line x1="158" y1="92" x2="176" y2="92" stroke="#2563eb" stroke-width="1.6" marker-end="url(#arr-b)"/>

  <!-- Step 2 -->
  <rect x="179" y="44" width="142" height="96" rx="7" fill="#fffbeb" stroke="#d97706" stroke-width="1.3"/>
  <text x="250" y="62" text-anchor="middle" fill="#92400e" font-size="9.2" font-weight="700">2. Kafka KRaft</text>
  <text x="250" y="78" text-anchor="middle" fill="#78350f" font-size="8.3" font-weight="600">stock.movements</text>
  <text x="250" y="93" text-anchor="middle" fill="#78350f" font-size="8.2">Key = str(productId)</text>
  <text x="250" y="108" text-anchor="middle" fill="#78350f" font-size="8.2">Orden estricto por</text>
  <text x="250" y="122" text-anchor="middle" fill="#78350f" font-size="8.2">producto en partición</text>

  <line x1="323" y1="92" x2="341" y2="92" stroke="#059669" stroke-width="1.6" marker-end="url(#arr-g)"/>

  <!-- Step 3 -->
  <rect x="344" y="44" width="186" height="96" rx="7" fill="#ecfdf5" stroke="#059669" stroke-width="1.3"/>
  <text x="437" y="62" text-anchor="middle" fill="#065f46" font-size="9.2" font-weight="700">3. Worker (perfil worker)</text>
  <text x="437" y="78" text-anchor="middle" fill="#334155" font-size="8.2">Grupo: store-stock-workers</text>
  <text x="437" y="92" text-anchor="middle" fill="#334155" font-size="8.2">• Idempotencia: status == PENDING</text>
  <text x="437" y="106" text-anchor="middle" fill="#334155" font-size="8.2">• ADD valida active en store-product</text>
  <text x="437" y="120" text-anchor="middle" fill="#334155" font-size="8.2">• Tupla (productId, lot, expDate)</text>

  <line x1="532" y1="92" x2="550" y2="92" stroke="#059669" stroke-width="1.6" marker-end="url(#arr-g)"/>

  <!-- Step 4 -->
  <rect x="553" y="44" width="132" height="96" rx="7" fill="#f8fafc" stroke="#334155" stroke-width="1.3"/>
  <text x="619" y="62" text-anchor="middle" fill="#0f172a" font-size="9.2" font-weight="700">4. PostgreSQL 16</text>
  <text x="619" y="78" text-anchor="middle" fill="#334155" font-size="8.2">Transacción atómica:</text>
  <text x="619" y="93" text-anchor="middle" fill="#065f46" font-size="8.2" font-weight="600">• COMPLETED (+stockId)</text>
  <text x="619" y="108" text-anchor="middle" fill="#b45309" font-size="8.2" font-weight="600">• FAILED (errorCode)</text>
  <text x="619" y="123" text-anchor="middle" fill="#475569" font-size="8">qty==0 → DELETE físico</text>

  <line x1="687" y1="92" x2="705" y2="92" stroke="#2563eb" stroke-width="1.6" marker-end="url(#arr-b)"/>

  <!-- Step 5 -->
  <rect x="708" y="44" width="100" height="96" rx="7" fill="#0f172a"/>
  <text x="758" y="64" text-anchor="middle" fill="#38bdf8" font-size="9.2" font-weight="700">5. Consulta</text>
  <text x="758" y="82" text-anchor="middle" fill="#e2e8f0" font-size="8">GET /operations</text>
  <text x="758" y="95" text-anchor="middle" fill="#e2e8f0" font-size="8">/{operationId}</text>
  <text x="758" y="114" text-anchor="middle" fill="#93c5fd" font-size="8">Polling desde</text>
  <text x="758" y="127" text-anchor="middle" fill="#93c5fd" font-size="8">store-portal</text>

  <!-- DLT Branch -->
  <line x1="437" y1="140" x2="437" y2="164" stroke="#dc2626" stroke-width="1.5" stroke-dasharray="4,2" marker-end="url(#arr-r)"/>
  <rect x="179" y="166" width="506" height="44" rx="7" fill="#fef2f2" stroke="#dc2626" stroke-width="1.2"/>
  <text x="432" y="184" text-anchor="middle" fill="#991b1b" font-size="9" font-weight="700">Dead-Letter Topic: stock.movements.dlt (Solo fallos técnicos / deserialización)</text>
  <text x="432" y="199" text-anchor="middle" fill="#7f1d1d" font-size="8.2">JSON corrupto o reintentos agotados (max 3, backoff 1s). Errores de negocio NUNCA van a DLT (se persisten como FAILED).</text>
</svg>
"""


def build_html(page_map: Dict[str, int]) -> str:
    toc_html = build_toc_html(page_map)
    return f"""<!DOCTYPE html>
<html lang="es">
<head>
  <meta charset="UTF-8">
  <title>Arquitectura Técnica de Store Platform</title>
  <style>{CSS}</style>
</head>
<body>

<!-- ==================== PORTADA ==================== -->
<section class="cover">
  <div class="pill-badge">STORE PLATFORM • DOCUMENTACIÓN TÉCNICA</div>
  <h1 class="cover-title">Arquitectura Técnica de <span class="accent">Store Platform</span></h1>
  <p class="cover-subtitle">
    Plataforma de Catálogo de Productos e Inventario Asíncrono: Diseño Contract-First (OpenAPI 3.0.3 / AsyncAPI 2.6.0),
    Gobernanza Agéntica OpenSpec, Microservicios Spring Boot 3.4 + Apache Kafka KRaft y Portal Operador React 19
  </p>

  <div class="exec-box">
    <div class="exec-box-title">Resumen Ejecutivo del Proyecto</div>
    <p>
      <strong>Store Platform</strong> (<code>poc-store-specs</code>) es una plataforma distribuida de gestión de catálogo de productos
      e inventario de stock construida bajo un enfoque estricto <strong>Contract-First</strong> y <strong>Spec-Driven Development (SDD)</strong>
      con <strong>OpenSpec</strong>. Su diseño separa de forma deliberada el gobierno centralizado de especificaciones, contratos y
      workflows agénticos (<code>store-specs</code>) de los repositorios de implementación libres de specs
      (<code>store-product</code>, <code>store-stock</code> y <code>store-portal</code>).
    </p>
    <p>
      El ecosistema combina un microservicio síncrono de catálogo de productos en Java 21 + Spring Boot 3.4.5 sobre PostgreSQL 16,
      un microservicio asíncrono de inventario respaldado por Apache Kafka 3.9 KRaft con escalado independiente por perfiles
      (<code>api</code> y <code>worker</code>) y un portal web React 19 + TypeScript 5.7 con tipado derivado automáticamente de los
      contratos OpenAPI. Ambos microservicios incorporan MapStruct, Lombok, RFC 9457 <code>ProblemDetail</code>, Spring Boot Actuator
      y Swagger UI interactivo.
    </p>
  </div>

  <hr class="meta-divider">

  <div class="meta-grid">
    <div>
      <div class="meta-label">Organización Multirepo</div>
      <div class="meta-value">store-specs • store-product • store-stock • store-portal</div>
    </div>
    <div>
      <div class="meta-label">Patrón Arquitectónico</div>
      <div class="meta-value">Contract-First (OpenAPI 3.0.3 + AsyncAPI 2.6.0) + OpenSpec SDD</div>
    </div>
    <div>
      <div class="meta-label">Microservicio de Productos</div>
      <div class="meta-value">Java 21 • Spring Boot 3.4.5 • PostgreSQL 16 (:5432) • HTTP :8080</div>
    </div>
    <div>
      <div class="meta-label">Microservicio de Stock</div>
      <div class="meta-value">Java 21 • Spring Boot 3.4.5 • Kafka KRaft (:9092) • PG (:5433) • HTTP :8081</div>
    </div>
    <div>
      <div class="meta-label">Portal Web Operador</div>
      <div class="meta-value">React 19 • TypeScript 5.7 • Vite 6 (:5173) • Tailwind CSS v4</div>
    </div>
    <div>
      <div class="meta-label">Observabilidad, Docs y Calidad</div>
      <div class="meta-value">Actuator • Swagger UI • AsyncAPI UI • 58 Tests BE + Vitest FE</div>
    </div>
  </div>
</section>

<!-- ==================== ÍNDICE GENERAL ==================== -->
<section class="page-break">
  <div class="toc-card">
    <h2 class="toc-title">Índice General</h2>
    <ul class="toc-list">
      {toc_html}
    </ul>
    <div class="toc-note">
      <strong>Navegación dual:</strong> Todos los elementos de este índice son enlaces clicables internos con su número de página exacto.
      Además, este PDF incorpora un árbol jerárquico completo de marcadores (<em>Document Outlines</em>) accesible desde el panel lateral
      de tu visor o editor PDF.
    </div>
  </div>
</section>

<!-- ==================== SECCIÓN 1 ==================== -->
<section class="page-break">
  <div class="section-banner" id="sec-1">
    <h2>1. Resumen del Proyecto y Arquitectura Global</h2>
    <p>Visión de conjunto: estrategia contract-first, gobierno OpenSpec, aislamiento multirepo, consistencia de stock y observabilidad.</p>
  </div>

  <h3 id="sec-1-1">1.1 Principios Arquitectónicos y Separación Multirepo</h3>
  <p>
    <strong>Store Platform</strong> demuestra cómo gobernar un sistema de microservicios y frontend con múltiples repositorios
    sin duplicar documentación ni perder consistencia entre contratos, código y pruebas. La arquitectura descansa sobre seis
    decisiones estructurales:
  </p>
  <ul>
    <li>
      <strong>Gobernanza Spec-Driven y Contract-First (OpenSpec + OpenAPI / AsyncAPI):</strong> <code>store-specs</code> actúa como
      fuente única de verdad para contratos REST (<code>contracts/product/openapi.yaml</code>, <code>contracts/stock/openapi.yaml</code>)
      y mensajería Kafka (<code>contracts/stock/asyncapi.yaml</code>). Los servicios Java generan interfaces y DTOs en compilación
      con <code>openapi-generator-maven-plugin</code> y el portal genera sus tipos TypeScript con <code>openapi-typescript</code>.
    </li>
    <li>
      <strong>Separación de Repositorios (Store Centralizado + Repos Spec-Free):</strong> Los repositorios de ejecución
      (<code>store-product</code>, <code>store-stock</code>, <code>store-portal</code>) no contienen carpetas <code>openspec/</code>,
      permitiendo orquestar cambios transversales desde un único workspace agéntico.
    </li>
    <li>
      <strong>Consistencia y Concurrencia en Inventario:</strong> Los comandos <code>ADD</code> y <code>REMOVE</code> se particionan en
      Kafka por <code>productId</code> (orden estricto por producto). La unicidad de tupla <code>(product_id, lot, expiration_date)</code>
      donde <code>NULL == NULL</code> se garantiza en PostgreSQL 16 mediante <code>UNIQUE NULLS NOT DISTINCT</code>, y las cantidades usan
      <code>NUMERIC(18, 4)</code> / <code>BigDecimal</code> para evitar deriva en punto flotante.
    </li>
    <li>
      <strong>Escalado Independiente por Perfiles en <code>store-stock</code>:</strong> Por defecto arrancan ambos perfiles
      (<code>api,worker</code>) para desarrollo local, pero en producción pueden desplegarse por separado
      (<code>--spring.profiles.active=api</code> o <code>--spring.profiles.active=worker</code> sin servidor HTTP).
    </li>
    <li>
      <strong>Errores HTTP Estandarizados (RFC 9457):</strong> Todas las respuestas <code>400</code>, <code>404</code>,
      <code>409</code> y <code>503</code> devuelven <code>ProblemDetail</code> con <code>Content-Type: application/problem+json</code>
      mediante <code>@RestControllerAdvice</code>.
    </li>
    <li>
      <strong>Observabilidad y Documentación Interactiva:</strong> Ambos microservicios exponen Spring Boot Actuator
      (<code>/actuator/health</code>, <code>liveness</code>, <code>readiness</code>, <code>/actuator/info</code>) y
      Swagger UI web mediante Springdoc OpenAPI (<code>/swagger-ui.html</code> y <code>/v3/api-docs</code>).
      Adicionalmente, <code>store-stock</code> empaqueta el contrato <code>asyncapi.yaml</code> en build y sirve una
      <strong>AsyncAPI UI</strong> Contract-First en <code>/asyncapi-ui.html</code> y <code>/asyncapi/asyncapi.yaml</code>.
    </li>
  </ul>

  <h3 id="sec-1-2">1.2 Diagrama de Arquitectura Global</h3>
  <div class="figure">
    <div class="figure-box">{SVG_ARCH_GLOBAL}</div>
    <div class="figure-caption">Figura 1.1: Arquitectura global multirepo de Store Platform, separación contract-first, mensajería Kafka KRaft y proxy Vite.</div>
  </div>

  <h3 id="sec-1-3">1.3 Matriz de Responsabilidades por Repositorio</h3>
  <table>
    <thead>
      <tr>
        <th style="width:17%;">Repositorio</th>
        <th style="width:27%;">Contenido Principal</th>
        <th style="width:36%;">Responsabilidad Principal</th>
        <th style="width:20%;">Puerto / Restricción</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><code>store-specs</code></td>
        <td><code>openspec/</code>, <code>.agents/</code>, <code>contracts/</code>, <code>docs/</code></td>
        <td>Gobernanza OpenSpec (5 specs maestras, 7 cambios archivados, skills y workflows <code>opsx-*</code>), contratos OpenAPI/AsyncAPI y documentación técnica.</td>
        <td>Sin código de aplicación ni tests runtime.</td>
      </tr>
      <tr>
        <td><code>store-product</code></td>
        <td><code>src/main/java/com/store/product/</code>, Flyway V1, <code>docker-compose.yml</code>, tests</td>
        <td>Microservicio REST síncrono de catálogo de productos (CRUD paginado, soft delete, reactivación), MapStruct, Actuator y Swagger UI.</td>
        <td>HTTP <code>:8080</code><br>PostgreSQL <code>:5432</code></td>
      </tr>
      <tr>
        <td><code>store-stock</code></td>
        <td><code>src/main/java/com/store/stock/</code>, Flyway V1, <code>docker-compose.yml</code>, tests</td>
        <td>Microservicio asíncrono de inventario: API <code>202 Accepted</code>, productor/consumidor Kafka, enriquecimiento vía <code>RestClient</code>, Actuator y Swagger UI.</td>
        <td>HTTP <code>:8081</code><br>PG <code>:5433</code> • Kafka <code>:9092</code></td>
      </tr>
      <tr>
        <td><code>store-portal</code></td>
        <td><code>src/api/</code>, <code>src/features/</code>, <code>src/generated/</code>, <code>vite.config.ts</code></td>
        <td>Portal web operador React 19 + TS para gestión de catálogo y movimientos asíncronos de stock con polling y renderizado RFC 9457.</td>
        <td>HTTP <code>:5173</code><br>Tipos generados desde OpenAPI.</td>
      </tr>
    </tbody>
  </table>
</section>

<!-- ==================== SECCIÓN 2 ==================== -->
<section class="page-break">
  <div class="section-banner" id="sec-2">
    <h2>2. Estructura de Carpetas del Proyecto (Folder Tree)</h2>
    <p>Mapa exacto de directorios y archivos en los cuatro repositorios hermanos bajo la raíz <code>poc-store-specs/</code>.</p>
  </div>

  <h3 id="sec-2-1">2.1 Repositorio store-specs (Gobierno OpenSpec, Contratos y Docs)</h3>
  <p>
    Repositorio central registrado como store standalone (<code>--store store-specs</code>), acompañado por el
    <code>README.md</code> en la raíz del workspace multirepo:
  </p>
  <pre class="code-block"><code>store-specs/
├── .openspec-store/
│   └── store.yaml                           <span class="cm"># Identificador del store standalone (--store store-specs)</span>
├── .agents/
│   ├── skills/openspec-*/SKILL.md           <span class="cm"># 6 skills OpenSpec (explore, propose, apply, update, sync, archive)</span>
│   └── workflows/opsx-*.md                  <span class="cm"># Workflows estandarizados para agentes IA</span>
├── contracts/
│   ├── product/
│   │   └── openapi.yaml                     <span class="cm"># Contrato autoritativo OpenAPI 3.0.3 — Store Product API</span>
│   └── stock/
│       ├── openapi.yaml                     <span class="cm"># Contrato autoritativo OpenAPI 3.0.3 — Store Stock API</span>
│       └── asyncapi.yaml                    <span class="cm"># Contrato autoritativo AsyncAPI 2.6.0 — Kafka stock.movements &amp; DLT</span>
├── docs/
│   ├── generate_tech_pdf.py                 <span class="cm"># Generador determinista 2 pasadas (HTML + SVG + Chrome + pypdf Outlines)</span>
│   ├── doc-tech.html                        <span class="cm"># Fuente HTML5/CSS3 generada</span>
│   └── doc-tech.pdf                         <span class="cm"># Documento técnico final A4 con doble índice</span>
└── openspec/
    ├── config.yaml                          <span class="cm"># Contexto global del proyecto y reglas por artefacto</span>
    ├── specs/                               <span class="cm"># 5 especificaciones maestras validadas (--strict)</span>
    │   ├── product-catalog-api/spec.md
    │   ├── stock-inventory-api/spec.md
    │   ├── store-product-service/spec.md
    │   ├── store-stock-service/spec.md
    │   └── store-portal-web/spec.md
    └── changes/
        └── archive/                         <span class="cm"># 7 cambios fundacionales y evolutivos completados y archivados</span></code></pre>

  <h3 id="sec-2-2">2.2 Repositorio store-product (Catálogo de Productos — Spring Boot)</h3>
  <pre class="code-block"><code>store-product/
├── pom.xml                                  <span class="cm"># Java 21, Spring Boot 3.4.5, OpenAPI Gen 7.12, MapStruct, Lombok, Springdoc 2.8.6</span>
├── docker-compose.yml                       <span class="cm"># PostgreSQL 16 Alpine en puerto 5432 (BD store_product)</span>
└── src/
    ├── main/
    │   ├── java/com/store/product/
    │   │   ├── StoreProductApplication.java <span class="cm"># Punto de entrada Spring Boot</span>
    │   │   ├── api/
    │   │   │   ├── ProductController.java   <span class="cm"># Implementa ProductsApi generada desde OpenAPI</span>
    │   │   │   └── GlobalExceptionHandler.java <span class="cm"># @RestControllerAdvice → RFC 9457 ProblemDetail (400/404/409)</span>
    │   │   ├── mapper/
    │   │   │   └── ProductMapper.java       <span class="cm"># Mapper MapStruct (componentModel="spring", unmappedTargetPolicy=ERROR)</span>
    │   │   ├── persistence/
    │   │   │   ├── ProductEntity.java       <span class="cm"># Entidad JPA @Entity (Lombok sin @Data)</span>
    │   │   │   └── ProductRepository.java   <span class="cm"># Spring Data JPA con filtrado paginado por active</span>
    │   │   └── service/
    │   │       ├── ProductService.java      <span class="cm"># Lógica CRUD, soft delete y validación de unicidad de code</span>
    │   │       ├── ProductNotFoundException.java
    │   │       └── DuplicateProductCodeException.java
    │   └── resources/
    │       ├── application.yml              <span class="cm"># Puerto 8080, Flyway, ddl-auto=validate, Actuator health/probes/info</span>
    │       └── db/migration/
    │           └── V1__create_products_table.sql
    └── test/
        ├── resources/docker-java.properties <span class="cm"># api.version=1.44 (compatibilidad Docker Engine 29+)</span>
        └── java/com/store/product/          <span class="cm"># 24 tests: Mapper, Repository, Service y ControllerIntegrationTest (Testcontainers)</span></code></pre>

  <h3 id="sec-2-3">2.3 Repositorio store-stock (Inventario Asíncrono — Spring Boot + Kafka)</h3>
  <pre class="code-block"><code>store-stock/
├── pom.xml                                  <span class="cm"># Java 21, Spring Boot 3.4.5, Spring Kafka, MapStruct, Springdoc 2.8.6, WireMock</span>
├── docker-compose.yml                       <span class="cm"># PostgreSQL 16 (:5433) + Apache Kafka 3.9.0 KRaft (:9092)</span>
└── src/
    ├── main/
    │   ├── java/com/store/stock/
    │   │   ├── StoreStockApplication.java
    │   │   ├── api/                         <span class="cm"># StockController, OperationsController, GlobalExceptionHandler</span>
    │   │   ├── client/                      <span class="cm"># ProductClient (RestClient → :8080), ProductServiceUnavailableException</span>
    │   │   ├── mapper/                      <span class="cm"># StockMapper (MapStruct DTO ↔ Entity)</span>
    │   │   ├── messaging/                   <span class="cm"># KafkaConfig, StockMovementProducer, StockMovementConsumer, payloads + DLT</span>
    │   │   ├── persistence/                 <span class="cm"># StockLineEntity/Repo, StockOperationEntity/Repo, enums de estado y error</span>
    │   │   └── service/                     <span class="cm"># StockCommandService, StockQueryService, StockMovementProcessor</span>
    │   └── resources/
    │       ├── application.yml              <span class="cm"># Puerto 8081, perfiles default: api,worker, Kafka, Actuator</span>
    │       ├── application-worker.yml       <span class="cm"># Activa web-application-type: none cuando profile = "worker &amp; !api"</span>
    │       ├── static/asyncapi-ui.html      <span class="cm"># UI interactiva AsyncAPI (@asyncapi/web-component → /asyncapi/asyncapi.yaml)</span>
    │       └── db/migration/
    │           └── V1__create_stock_tables.sql
    └── test/
        ├── resources/docker-java.properties
        └── java/com/store/stock/            <span class="cm"># 34 tests: Mapper, Client, WebMvc, Persistence, Kafka, E2E y WorkerProfile</span></code></pre>

  <h3 id="sec-2-4">2.4 Repositorio store-portal (Portal Web Operador — React 19 + Vite)</h3>
  <pre class="code-block"><code>store-portal/
├── package.json &amp; package-lock.json         <span class="cm"># React 19, TypeScript 5.7, Vite 6.1, Tailwind CSS v4, Vitest 3</span>
├── vite.config.ts                           <span class="cm"># Puerto 5173 + proxy /api/v1/products (:8080) y /api/v1/stock (:8081)</span>
├── scripts/generate-api.mjs                 <span class="cm"># Ejecuta openapi-typescript sobre ../store-specs/contracts/*</span>
└── src/
    ├── main.tsx, App.tsx, index.css         <span class="cm"># Navegación principal entre Catálogo de Productos e Inventario</span>
    ├── generated/                           <span class="cm"># product-api.d.ts y stock-api.d.ts (generados, nunca editados a mano)</span>
    ├── api/                                 <span class="cm"># httpClient.ts (RFC 9457), productsApi.ts, stockApi.ts + tests</span>
    ├── components/                          <span class="cm"># AlertBanner.tsx, Pagination.tsx, StatusBadge.tsx</span>
    └── features/
        ├── products/                        <span class="cm"># ProductsPage.tsx, ProductFormModal.tsx + tests RTL</span>
        └── stock/                           <span class="cm"># StockPage.tsx, StockMovementModal.tsx, RecentOperationsPanel.tsx + tests</span></code></pre>
</section>

<!-- ==================== SECCIÓN 3 ==================== -->
<section class="page-break">
  <div class="section-banner" id="sec-3">
    <h2>3. Gobernanza Spec-Driven y Flujo Agéntico (OpenSpec)</h2>
    <p>Separación entre especificaciones duraderas, planificación de cambios y ejecución verificable multirepo.</p>
  </div>

  <h3 id="sec-3-1">3.1 Store Centralizado vs. Repositorios Spec-Free</h3>
  <p>
    La plataforma emplea un <strong>store standalone registrado</strong> (<code>store-specs</code>) conectado a un
    <em>workset</em> OpenSpec (<code>poc-store-specs</code>) que agrupa los cuatro repositorios. Toda la configuración de
    arquitectura y convenciones vive en <code>store-specs/openspec/config.yaml</code>, de modo que cada nueva propuesta o
    implementación hereda automáticamente los estándares de Java 21, Spring Boot 3.4, MapStruct, Lombok, Actuator, RFC 9457
    y Testcontainers.
  </p>

  <h3 id="sec-3-2">3.2 Ciclo de Vida Agéntico de Cambios</h3>
  <div class="figure">
    <div class="figure-box">{SVG_OPENSPEC_FLOW}</div>
    <div class="figure-caption">Figura 3.1: Flujo agéntico de 4 fases con frontera estricta entre planificación (explore/propose) e implementación (apply/archive).</div>
  </div>
  <ul>
    <li><strong>Frontera Planning vs. Execution:</strong> Las fases <code>explore</code> y <code>propose</code> prohíben editar código fuente, forzando el acuerdo previo sobre migraciones SQL, concurrencia, contratos y estrategia de testing.</li>
    <li><strong>Trazabilidad por Repositorio:</strong> Cada tarea en <code>tasks.md</code> lleva prefijo explícito (<code>[store-product]</code>, <code>[store-stock]</code>, <code>[store-portal]</code>, <code>[store-specs]</code>) y criterio de verificación real.</li>
    <li><strong>Sincronización de Delta Specs al Archivar:</strong> Cada cambio define únicamente su delta (<code>ADDED</code> / <code>MODIFIED</code> / <code>REMOVED</code>) y al archivarse se fusiona y valida con <code>openspec validate --specs</code>.</li>
  </ul>

  <h3 id="sec-3-3">3.3 Especificaciones Maestras y Cambios Archivados</h3>
  <table>
    <thead>
      <tr>
        <th style="width:28%;">Spec Maestra (<code>openspec/specs/</code>)</th>
        <th style="width:42%;">Cobertura Funcional</th>
        <th style="width:30%;">Cambios Archivados Asociados</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><code>product-catalog-api</code></td>
        <td>Contrato REST CRUD de productos, paginación, soft delete y errores RFC 9457.</td>
        <td><code>2026-12-12-product-crud-contract</code></td>
      </tr>
      <tr>
        <td><code>stock-inventory-api</code></td>
        <td>Contrato REST 202 + AsyncAPI Kafka para movimientos <code>ADD</code>/<code>REMOVE</code> y DLT.</td>
        <td><code>2026-12-12-stock-async-contract</code></td>
      </tr>
      <tr>
        <td><code>store-product-service</code></td>
        <td>Codegen OpenAPI, Flyway, persistencia CRUD, MapStruct y Actuator health/probes.</td>
        <td><code>2026-12-13-implement-store-product</code><br><code>2026-12-13-store-product-mapstruct-actuator</code></td>
      </tr>
      <tr>
        <td><code>store-stock-service</code></td>
        <td>Perfiles <code>api</code>/<code>worker</code>, Kafka, idempotencia, MapStruct y Actuator.</td>
        <td><code>2026-12-13-implement-store-stock-service</code><br><code>2026-12-13-store-stock-mapstruct-actuator</code></td>
      </tr>
      <tr>
        <td><code>store-portal-web</code></td>
        <td>SPA React 19, tipos OpenAPI, proxy Vite, gestión de productos y polling de stock.</td>
        <td><code>2026-12-13-implement-store-portal</code></td>
      </tr>
    </tbody>
  </table>
</section>

<!-- ==================== SECCIÓN 4 ==================== -->
<section class="page-break">
  <div class="section-banner" id="sec-4">
    <h2>4. Contratos, Persistencia y Diseño de Microservicios Backend</h2>
    <p>Endpoints REST OpenAPI 3.0.3, esquema PostgreSQL 16 con Flyway, mapeo MapStruct y observabilidad operativa.</p>
  </div>

  <h3 id="sec-4-1">4.1 Contrato OpenAPI y Diseño de store-product (:8080)</h3>
  <p>
    Genera la interfaz <code>ProductsApi</code> y los modelos DTO a partir de <code>contracts/product/openapi.yaml</code>
    (ruta sobrescribible mediante <code>-Dproduct.openapi.spec=...</code>):
  </p>
  <table>
    <thead>
      <tr>
        <th style="width:10%;">Método</th>
        <th style="width:27%;">Ruta</th>
        <th style="width:18%;">operationId</th>
        <th style="width:45%;">Comportamiento y Códigos HTTP</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><span class="badge-method m-get">GET</span></td>
        <td><code>/api/v1/products</code></td>
        <td><code>listProducts</code></td>
        <td>Listado paginado (<code>page</code>, <code>size</code> 1..100, filtro opcional <code>active</code>). Si se omite <code>active</code>, devuelve activos e inactivos (<code>200</code> / <code>400</code>).</td>
      </tr>
      <tr>
        <td><span class="badge-method m-post">POST</span></td>
        <td><code>/api/v1/products</code></td>
        <td><code>createProduct</code></td>
        <td>Crea producto con <code>active=true</code> por defecto (<code>201</code>). Código duplicado → <code>409 Conflict</code>; validación → <code>400</code>.</td>
      </tr>
      <tr>
        <td><span class="badge-method m-get">GET</span></td>
        <td><code>/api/v1/products/&#123;productId&#125;</code></td>
        <td><code>getProductById</code></td>
        <td>Recupera detalle por ID (<code>200</code>) o <code>404 Not Found</code> en formato RFC 9457.</td>
      </tr>
      <tr>
        <td><span class="badge-method m-put">PUT</span></td>
        <td><code>/api/v1/products/&#123;productId&#125;</code></td>
        <td><code>updateProduct</code></td>
        <td>Reemplazo completo de campos; soporta reactivación (<code>active: true</code>). Códigos <code>200</code> / <code>400</code> / <code>404</code> / <code>409</code>.</td>
      </tr>
      <tr>
        <td><span class="badge-method m-del">DELETE</span></td>
        <td><code>/api/v1/products/&#123;productId&#125;</code></td>
        <td><code>deleteProduct</code></td>
        <td>Borrado lógico (<em>soft delete</em>: <code>active = false</code>) preservando integridad referencial (<code>204</code> / <code>404</code>).</td>
      </tr>
    </tbody>
  </table>

  <h3 id="sec-4-2">4.2 Contrato OpenAPI y Diseño de store-stock (:8081)</h3>
  <p>
    Genera <code>StockApi</code> y <code>OperationsApi</code> desde <code>contracts/stock/openapi.yaml</code>
    (sobrescribible con <code>-Dstock.openapi.spec=...</code>):
  </p>
  <table>
    <thead>
      <tr>
        <th style="width:10%;">Método</th>
        <th style="width:31%;">Ruta</th>
        <th style="width:20%;">operationId</th>
        <th style="width:39%;">Comportamiento y Códigos HTTP</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><span class="badge-method m-get">GET</span></td>
        <td><code>/api/v1/stock</code></td>
        <td><code>listStock</code></td>
        <td>Listado paginado filtrable por <code>productId</code>, <code>lot</code> y <code>expirationDate</code>, enriquecido con datos de <code>store-product</code> (<code>200</code> / <code>400</code> / <code>503</code>).</td>
      </tr>
      <tr>
        <td><span class="badge-method m-post">POST</span></td>
        <td><code>/api/v1/stock/add</code></td>
        <td><code>addStock</code></td>
        <td>Valida payload, registra operación <code>PENDING</code> y publica comando <code>ADD</code> en Kafka (<code>202 Accepted</code> + cabecera <code>Location</code>).</td>
      </tr>
      <tr>
        <td><span class="badge-method m-post">POST</span></td>
        <td><code>/api/v1/stock/remove</code></td>
        <td><code>removeStock</code></td>
        <td>Valida payload, registra operación <code>PENDING</code> y publica comando <code>REMOVE</code> en Kafka (<code>202 Accepted</code> + cabecera <code>Location</code>).</td>
      </tr>
      <tr>
        <td><span class="badge-method m-get">GET</span></td>
        <td><code>/api/v1/stock/operations/&#123;operationId&#125;</code></td>
        <td><code>getStockOperationStatus</code></td>
        <td>Consulta estado (<code>PENDING</code>, <code>COMPLETED</code>, <code>FAILED</code>), <code>stockId</code> y detalle de error de negocio (<code>200</code> / <code>404</code>).</td>
      </tr>
    </tbody>
  </table>

  <h3 id="sec-4-3">4.3 Esquema Relacional PostgreSQL 16 y Migraciones Flyway</h3>
  <p>
    Ambos microservicios desactivan la autogeneración de DDL (<code>spring.jpa.hibernate.ddl-auto=validate</code>) y versionan
    su esquema con Flyway:
  </p>
  <table>
    <thead>
      <tr>
        <th style="width:19%;">BD / Tabla</th>
        <th style="width:45%;">Columnas Principales</th>
        <th style="width:36%;">Restricciones e Índices Clave</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><code>store_product</code><br><code>products</code></td>
        <td><code>product_id</code> (BIGSERIAL PK), <code>code</code> (VARCHAR 50), <code>description</code> (VARCHAR 255), <code>active</code> (BOOLEAN DEFAULT TRUE)</td>
        <td>Restricción <code>UNIQUE(code)</code>; soft delete mediante flag <code>active</code> sin borrado físico.</td>
      </tr>
      <tr>
        <td><code>store_stock</code><br><code>stock_lines</code></td>
        <td><code>stock_id</code> (BIGSERIAL PK), <code>product_id</code> (BIGINT), <code>quantity</code> (NUMERIC 18,4), <code>lot</code> (VARCHAR 50 NULL), <code>expiration_date</code> (DATE NULL)</td>
        <td><code>CHECK (quantity &gt; 0)</code>; <code>UNIQUE NULLS NOT DISTINCT (product_id, lot, expiration_date)</code>; índice <code>idx_stock_lines_product_id</code>.</td>
      </tr>
      <tr>
        <td><code>store_stock</code><br><code>stock_operations</code></td>
        <td><code>operation_id</code> (UUID PK), <code>operation_type</code> (ADD/REMOVE), <code>status</code> (PENDING/COMPLETED/FAILED), <code>product_id</code>, <code>quantity</code>, <code>lot</code>, <code>expiration_date</code>, <code>stock_id</code>, <code>error_code</code>, <code>error_detail</code>, <code>created_at</code>, <code>updated_at</code></td>
        <td>Checks de dominio sobre <code>operation_type</code>, <code>status</code> y <code>quantity &gt; 0</code>; base de idempotencia del worker.</td>
      </tr>
    </tbody>
  </table>

  <h3 id="sec-4-4">4.4 Errores RFC 9457 (ProblemDetail), MapStruct y Observabilidad</h3>
  <div class="callout-info">
    <div class="callout-title">Convenciones Backend Unificadas</div>
    <p>
      <strong>Mapeo compile-time:</strong> MapStruct <code>1.6.3</code> con <code>componentModel = "spring"</code> y
      <code>unmappedTargetPolicy = ReportingPolicy.ERROR</code>, encadenando <code>lombok</code> → <code>lombok-mapstruct-binding</code> →
      <code>mapstruct-processor</code> en <code>maven-compiler-plugin</code>.<br>
      <strong>Salud, Swagger UI y AsyncAPI UI:</strong> Actuator expone <code>/actuator/health</code> (con <code>show-details: always</code> y
      <code>probes.enabled: true</code> para <code>liveness</code>/<code>readiness</code>) e <code>/actuator/info</code>.
      Springdoc OpenAPI (<code>2.8.6</code>) expone <code>/swagger-ui.html</code> y <code>/v3/api-docs</code>. En <code>store-stock</code>,
      <code>maven-antrun-plugin</code> copia <code>${{stock.asyncapi.spec}}</code> a <code>static/asyncapi/asyncapi.yaml</code> para servirlo junto a
      <code>/asyncapi-ui.html</code> (<code>@asyncapi/web-component</code> vía CDN).
    </p>
  </div>
</section>

<!-- ==================== SECCIÓN 5 ==================== -->
<section class="page-break">
  <div class="section-banner" id="sec-5">
    <h2>5. Flujo Asíncrono de Stock con Kafka KRaft y Escalado por Perfiles</h2>
    <p>Procesamiento ordenado por producto, idempotencia transaccional, separación de errores de negocio vs. DLT y despliegue desacoplado.</p>
  </div>

  <h3 id="sec-5-1">5.1 Diagrama de Flujo End-to-End (API → Kafka → Worker → PostgreSQL)</h3>
  <div class="figure">
    <div class="figure-box">{SVG_STOCK_FLOW}</div>
    <div class="figure-caption">Figura 5.1: Pipeline asíncrono de movimientos de stock en store-stock con particionamiento por productId y DLT técnico.</div>
  </div>

  <h3 id="sec-5-2">5.2 Semántica de Negocio, Idempotencia y Dead-Letter Topic (DLT)</h3>
  <ul>
    <li>
      <strong>Emparejamiento Exacto de Tupla:</strong> Tanto <code>ADD</code> como <code>REMOVE</code> buscan la línea exacta por
      <code>(productId, lot, expirationDate)</code> donde <code>null == null</code>.
    </li>
    <li>
      <strong>Reglas de <code>ADD</code>:</strong> Valida vía <code>ProductClient</code> que el producto existe y está activo
      (<code>active = true</code>) en <code>store-product</code>. Si no existe → <code>PRODUCT_NOT_FOUND</code>; si está inactivo →
      <code>PRODUCT_INACTIVE</code>. Si es válido, inserta nueva fila o incrementa <code>quantity</code> con aritmética <code>BigDecimal</code>.
    </li>
    <li>
      <strong>Reglas de <code>REMOVE</code>:</strong> Si no existe la tupla → <code>STOCK_NOT_FOUND</code>; si la cantidad solicitada supera
      la disponible → <code>INSUFFICIENT_STOCK</code>; si coincide exactamente → <strong>elimina físicamente la fila</strong>
      (nunca persiste <code>quantity = 0</code>); si es menor → decrementa <code>quantity</code>.
    </li>
    <li>
      <strong>Idempotencia bajo <em>at-least-once</em>:</strong> Antes de mutar <code>stock_lines</code>, el worker comprueba dentro de la
      misma transacción que <code>stock_operations.status == PENDING</code>; entregas duplicadas se descartan de forma segura.
    </li>
    <li>
      <strong>Frontera Negocio vs. DLT:</strong> Los cuatro errores de negocio marcan la operación como <code>FAILED</code> en PostgreSQL y
      hacen commit del offset sin reintentos. Solo fallos técnicos (JSON inválido o reintentos agotados tras 3 intentos con 1s de backoff)
      se envían a <code>stock.movements.dlt</code>.
    </li>
  </ul>

  <h3 id="sec-5-3">5.3 Escalado Independiente de Perfiles (api, worker y modo combinado)</h3>
  <table>
    <thead>
      <tr>
        <th style="width:22%;">Modo de Ejecución</th>
        <th style="width:28%;">Perfil Spring</th>
        <th style="width:50%;">Comportamiento Operativo</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><strong>Desarrollo Local (default)</strong></td>
        <td><code>api,worker</code> (por defecto)</td>
        <td>Levanta servidor HTTP en <code>:8081</code>, productor Kafka y consumidor <code>store-stock-workers</code> en una sola JVM.</td>
      </tr>
      <tr>
        <td><strong>Solo API REST</strong></td>
        <td><code>--spring.profiles.active=api</code></td>
        <td>Expone endpoints REST, Swagger UI y Actuator; publica comandos en <code>stock.movements</code> sin consumir mensajes.</td>
      </tr>
      <tr>
        <td><strong>Solo Worker Kafka</strong></td>
        <td><code>--spring.profiles.active=worker</code></td>
        <td>Activa <code>application-worker.yml</code> (<code>on-profile: "worker &amp; !api"</code> → <code>web-application-type: none</code>), escalando consumidores sin abrir puerto HTTP.</td>
      </tr>
    </tbody>
  </table>
</section>

<!-- ==================== SECCIÓN 6 ==================== -->
<section class="page-break">
  <div class="section-banner" id="sec-6">
    <h2>6. Aplicación Frontend (store-portal)</h2>
    <p>Portal web operador en React 19 + TypeScript estricto con tipado OpenAPI, proxy Vite y seguimiento de operaciones asíncronas.</p>
  </div>

  <h3 id="sec-6-1">6.1 Generación de Tipos desde OpenAPI y Proxy Vite</h3>
  <ul>
    <li>
      <strong>Cero Deriva de Contratos:</strong> El script <code>npm run generate:api</code> (<code>scripts/generate-api.mjs</code>)
      invoca <code>openapi-typescript</code> directamente contra <code>../store-specs/contracts/product/openapi.yaml</code> y
      <code>../store-specs/contracts/stock/openapi.yaml</code>, generando <code>src/generated/product-api.d.ts</code> y
      <code>src/generated/stock-api.d.ts</code>.
    </li>
    <li>
      <strong>Proxy de Desarrollo sin CORS:</strong> En <code>vite.config.ts</code>, Vite enruta <code>/api/v1/products</code> hacia
      <code>http://localhost:8080</code> (<code>VITE_PRODUCT_API_TARGET</code>) y <code>/api/v1/stock</code> hacia
      <code>http://localhost:8081</code> (<code>VITE_STOCK_API_TARGET</code>), evitando configuraciones CORS ad-hoc en desarrollo.
    </li>
  </ul>

  <h3 id="sec-6-2">6.2 Módulos UI, Polling Asíncrono y Renderizado de Errores</h3>
  <table>
    <thead>
      <tr>
        <th style="width:24%;">Módulo</th>
        <th style="width:30%;">Archivos Clave</th>
        <th style="width:46%;">Funcionalidad</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><strong>Cliente HTTP y Errores</strong></td>
        <td><code>src/api/httpClient.ts</code>, <code>productsApi.ts</code>, <code>stockApi.ts</code></td>
        <td>Normaliza respuestas <code>application/problem+json</code> (RFC 9457) extrayendo <code>title</code>, <code>status</code> y <code>detail</code> para mostrarlos en <code>AlertBanner</code>.</td>
      </tr>
      <tr>
        <td><strong>Catálogo de Productos</strong></td>
        <td><code>ProductsPage.tsx</code>, <code>ProductFormModal.tsx</code></td>
        <td>Tabla paginada con filtro <em>Todos / Activos / Inactivos</em>, alta, edición, soft delete y reactivación inmediata de productos.</td>
      </tr>
      <tr>
        <td><strong>Inventario y Operaciones</strong></td>
        <td><code>StockPage.tsx</code>, <code>StockMovementModal.tsx</code>, <code>RecentOperationsPanel.tsx</code></td>
        <td>Consulta filtrada enriquecida con nombre/código de producto, envío de movimientos <code>ADD</code>/<code>REMOVE</code> (<code>202</code>) y panel de operaciones recientes con polling automático hasta estado terminal (<code>COMPLETED</code> / <code>FAILED</code>).</td>
      </tr>
    </tbody>
  </table>
</section>

<!-- ==================== SECCIÓN 7 ==================== -->
<section class="page-break">
  <div class="section-banner" id="sec-7">
    <h2>7. Stack Tecnológico y Matriz Completa de Dependencias</h2>
    <p>Inventario exacto de librerías, versiones, plugins de compilación, infraestructura Docker y suites de verificación.</p>
  </div>

  <h3 id="sec-7-1">7.1 Dependencias Backend (store-product y store-stock)</h3>
  <table>
    <thead>
      <tr>
        <th style="width:31%;">Dependencia / Plugin</th>
        <th style="width:14%;">Versión</th>
        <th style="width:18%;">Aplica a</th>
        <th style="width:37%;">Función en la Plataforma</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><code>spring-boot-starter-parent</code> + Java</td>
        <td><code>3.4.5</code> / <code>21</code></td>
        <td>Ambos</td>
        <td>Base de microservicios Spring Web, Data JPA, Validation y Actuator.</td>
      </tr>
      <tr>
        <td><code>spring-kafka</code></td>
        <td>Managed (3.4.5)</td>
        <td><code>store-stock</code></td>
        <td>Productor y consumidor Kafka con gestión de reintentos y DLT.</td>
      </tr>
      <tr>
        <td><code>flyway-core</code> + <code>flyway-database-postgresql</code> + <code>postgresql</code></td>
        <td>Managed (3.4.5)</td>
        <td>Ambos</td>
        <td>Migraciones SQL versionadas (<code>V1__*</code>) y driver JDBC PostgreSQL 16.</td>
      </tr>
      <tr>
        <td><code>openapi-generator-maven-plugin</code></td>
        <td><code>7.12.0</code></td>
        <td>Ambos</td>
        <td>Generación compile-time de interfaces Spring (<code>interfaceOnly=true</code>) y DTOs desde <code>store-specs</code>.</td>
      </tr>
      <tr>
        <td><code>springdoc-openapi-starter-webmvc-ui</code></td>
        <td><code>2.8.6</code></td>
        <td>Ambos</td>
        <td>Exposición de Swagger UI web (<code>/swagger-ui.html</code>) y especificación JSON (<code>/v3/api-docs</code>).</td>
      </tr>
      <tr>
        <td><code>maven-antrun-plugin</code> + <code>@asyncapi/web-component</code></td>
        <td><code>3.1.0</code> / <code>1.4.10</code></td>
        <td><code>store-stock</code></td>
        <td>Empaquetado build-time de <code>asyncapi.yaml</code> (<code>-Dstock.asyncapi.spec</code>) y renderizado Contract-First en <code>/asyncapi-ui.html</code>.</td>
      </tr>
      <tr>
        <td><code>mapstruct</code> + <code>lombok</code> + <code>lombok-mapstruct-binding</code></td>
        <td><code>1.6.3</code> / <code>0.2.0</code></td>
        <td>Ambos</td>
        <td>Mapeo DTO ↔ Entity sin reflexión y reducción de boilerplate en tiempo de compilación.</td>
      </tr>
      <tr>
        <td><code>spring-boot-starter-actuator</code></td>
        <td>Managed (3.4.5)</td>
        <td>Ambos</td>
        <td>Endpoints <code>/actuator/health</code> (liveness/readiness + BD) y <code>/actuator/info</code>.</td>
      </tr>
      <tr>
        <td><code>testcontainers</code> (PG + Kafka), <code>wiremock-standalone</code>, <code>awaitility</code></td>
        <td>Managed / <code>3.12.1</code></td>
        <td>Test (BE)</td>
        <td>Pruebas de integración reales contra PostgreSQL 16, Kafka KRaft y stubs HTTP de <code>store-product</code>.</td>
      </tr>
    </tbody>
  </table>

  <h3 id="sec-7-2">7.2 Dependencias Frontend (store-portal)</h3>
  <table>
    <thead>
      <tr>
        <th style="width:32%;">Paquete</th>
        <th style="width:16%;">Versión</th>
        <th style="width:14%;">Ámbito</th>
        <th style="width:38%;">Función en store-portal</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><code>react</code> + <code>react-dom</code></td>
        <td><code>^19.0.0</code></td>
        <td>Runtime</td>
        <td>Motor SPA de componentes funcionales y hooks.</td>
      </tr>
      <tr>
        <td><code>typescript</code> + <code>vite</code> + <code>@vitejs/plugin-react</code></td>
        <td><code>^5.7.3</code> / <code>^6.1.0</code></td>
        <td>Build</td>
        <td>Compilación estricta (<code>tsc -b</code>), bundling rápido y servidor dev con proxy.</td>
      </tr>
      <tr>
        <td><code>tailwindcss</code> + <code>@tailwindcss/vite</code></td>
        <td><code>^4.0.0</code></td>
        <td>Estilos</td>
        <td>Sistema de utilidades CSS v4 integrado nativamente en Vite.</td>
      </tr>
      <tr>
        <td><code>openapi-typescript</code></td>
        <td><code>^7.6.1</code></td>
        <td>Contrato</td>
        <td>Generación automática de tipos TS desde los contratos OpenAPI de <code>store-specs</code>.</td>
      </tr>
      <tr>
        <td><code>vitest</code> + <code>@testing-library/react</code> + <code>jsdom</code></td>
        <td><code>^3.0.5</code> / <code>^16.2.0</code></td>
        <td>Testing</td>
        <td>Pruebas unitarias y de interacción UI para API clients, catálogo y movimientos de stock.</td>
      </tr>
    </tbody>
  </table>

  <h3 id="sec-7-3">7.3 Infraestructura Local, Contenedores y Calidad Verificada</h3>
  <table>
    <thead>
      <tr>
        <th style="width:24%;">Componente</th>
        <th style="width:30%;">Imagen / Herramienta</th>
        <th style="width:46%;">Configuración y Estado Verificado</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><strong>PostgreSQL Productos</strong></td>
        <td><code>postgres:16-alpine</code></td>
        <td>Contenedor <code>store-product-postgres</code>, puerto <code>5432</code>, BD/usuario <code>store_product</code>, healthcheck <code>pg_isready</code>.</td>
      </tr>
      <tr>
        <td><strong>PostgreSQL Stock</strong></td>
        <td><code>postgres:16-alpine</code></td>
        <td>Contenedor <code>store-stock-postgres</code>, puerto <code>5433</code>, BD/usuario <code>store_stock</code>, healthcheck <code>pg_isready</code>.</td>
      </tr>
      <tr>
        <td><strong>Apache Kafka KRaft</strong></td>
        <td><code>apache/kafka:3.9.0</code></td>
        <td>Contenedor <code>store-stock-kafka</code>, puerto <code>9092</code>, modo KRaft (broker+controller), auto-creación de topics habilitada.</td>
      </tr>
      <tr>
        <td><strong>Batería de Calidad</strong></td>
        <td>OpenSpec + Maven + Vitest</td>
        <td>5/5 specs OpenSpec validadas; <strong>24/24</strong> tests en <code>store-product</code>; <strong>34/34</strong> tests en <code>store-stock</code>; tests y build de <code>store-portal</code>.</td>
      </tr>
    </tbody>
  </table>
</section>

<!-- ==================== SECCIÓN 8 ==================== -->
<section class="page-break">
  <div class="section-banner" id="sec-8">
    <h2>8. Guía de Arranque Local, Swagger/AsyncAPI UI y Pruebas</h2>
    <p>Procedimiento paso a paso para levantar infraestructura, microservicios, portal web, Swagger/AsyncAPI UI y suites de test.</p>
  </div>

  <h3 id="sec-8-1">8.1 Prerrequisitos y Arranque de Infraestructura (Docker Compose)</h3>
  <p>
    <strong>Prerrequisitos:</strong> Java 21 (JDK 21), Maven 3.9+, Node.js 20+ / npm y Docker Desktop (o Docker Engine compatible).
    Desde la raíz <code>poc-store-specs/</code>, levanta primero PostgreSQL y Kafka:
  </p>
  <pre class="code-block"><code><span class="cm"># 1. PostgreSQL 16 para store-product (puerto 5432)</span>
docker compose -f store-product/docker-compose.yml up -d

<span class="cm"># 2. PostgreSQL 16 (puerto 5433) + Apache Kafka KRaft (puerto 9092) para store-stock</span>
docker compose -f store-stock/docker-compose.yml up -d</code></pre>

  <h3 id="sec-8-2">8.2 Arranque de Microservicios y Portal Web</h3>
  <p>Abre tres terminales (asegurando <code>JAVA_HOME</code> apuntando a Java 21 en los microservicios):</p>
  <pre class="code-block"><code><span class="cm"># Terminal 1 — Microservicio de Productos (http://localhost:8080)</span>
mvn -f store-product/pom.xml spring-boot:run

<span class="cm"># Terminal 2 — Microservicio de Stock (http://localhost:8081, perfiles api,worker activos)</span>
mvn -f store-stock/pom.xml spring-boot:run

<span class="cm"># (Opcional) Despliegue separado de perfiles en store-stock:</span>
mvn -f store-stock/pom.xml spring-boot:run -Dspring-boot.run.profiles=api
mvn -f store-stock/pom.xml spring-boot:run -Dspring-boot.run.profiles=worker

<span class="cm"># Terminal 3 — Portal Web React (http://localhost:5173)</span>
cd store-portal &amp;&amp; npm install &amp;&amp; npm run generate:api &amp;&amp; npm run dev</code></pre>

  <h3 id="sec-8-3">8.3 Acceso a Swagger UI, AsyncAPI UI, Actuator y cURL</h3>
  <table>
    <thead>
      <tr>
        <th style="width:17%;">Servicio</th>
        <th style="width:37%;">Swagger UI / AsyncAPI UI</th>
        <th style="width:27%;">Actuator Health &amp; Info</th>
        <th style="width:19%;">Endpoint Base</th>
      </tr>
    </thead>
    <tbody>
      <tr>
        <td><code>store-product</code></td>
        <td><code>http://localhost:8080/swagger-ui.html</code><br><code>http://localhost:8080/v3/api-docs</code></td>
        <td><code>http://localhost:8080/actuator/health</code><br><code>.../health/liveness</code> • <code>.../readiness</code></td>
        <td><code>/api/v1/products</code></td>
      </tr>
      <tr>
        <td><code>store-stock</code></td>
        <td><code>http://localhost:8081/swagger-ui.html</code><br><code>http://localhost:8081/v3/api-docs</code><br><code>http://localhost:8081/asyncapi-ui.html</code><br><code>http://localhost:8081/asyncapi/asyncapi.yaml</code></td>
        <td><code>http://localhost:8081/actuator/health</code><br><code>.../health/liveness</code> • <code>.../readiness</code></td>
        <td><code>/api/v1/stock</code></td>
      </tr>
      <tr>
        <td><code>store-portal</code></td>
        <td>Interfaz Web Operador</td>
        <td>Proxy automático a <code>:8080</code> y <code>:8081</code></td>
        <td><code>http://localhost:5173</code></td>
      </tr>
    </tbody>
  </table>

  <p>Ejemplo de prueba rápida extremo a extremo desde consola (creación de producto → entrada de stock → consulta de estado):</p>
  <pre class="code-block"><code><span class="cm"># 1. Crear un producto en store-product (201 Created)</span>
curl -s -X POST http://localhost:8080/api/v1/products \
  -H "Content-Type: application/json" \
  -d '&#123;"code":"SKU-100","description":"Organic Coffee Beans 1kg"&#125;'

<span class="cm"># 2. Enviar movimiento ADD asíncrono a store-stock (202 Accepted → devuelve operationId)</span>
curl -s -X POST http://localhost:8081/api/v1/stock/add \
  -H "Content-Type: application/json" \
  -d '&#123;"productId":1,"quantity":15.5,"lot":"LOT-2026-A","expirationDate":"2027-06-30"&#125;'

<span class="cm"># 3. Consultar estado de la operación y stock enriquecido</span>
curl -s http://localhost:8081/api/v1/stock/operations/&lt;operationId&gt;
curl -s "http://localhost:8081/api/v1/stock?productId=1"</code></pre>

  <h3 id="sec-8-4">8.4 Ejecución de Suites Automatizadas y Regeneración del PDF</h3>
  <pre class="code-block"><code><span class="cm"># Tests backend (requieren Docker activo para Testcontainers PostgreSQL 16 y Kafka)</span>
mvn -f store-product/pom.xml test
mvn -f store-stock/pom.xml test

<span class="cm"># Tests y build de producción del portal web</span>
npm --prefix store-portal test &amp;&amp; npm --prefix store-portal run build

<span class="cm"># Validación estricta de especificaciones OpenSpec</span>
openspec validate --specs</code></pre>

  <div class="callout-info">
    <div class="callout-title">Regeneración Determinista de Este Manual Técnico</div>
    <p>
      Este documento se genera de forma reproducible desde <code>store-specs/docs/generate_tech_pdf.py</code> ejecutando
      <code>uv run --with pypdf python3 docs/generate_tech_pdf.py</code>. El script realiza una compilación en dos pasadas mediante
      Google Chrome headless para resolver el número de página exacto de cada apartado en el índice interno e inyecta el árbol completo
      de marcadores laterales (<em>Document Outlines</em>) con <code>pypdf</code>.
    </p>
  </div>
</section>

</body>
</html>
"""


def compile_chrome_pdf(html_path: Path, pdf_path: Path) -> None:
    cmd = [
        CHROME_BIN,
        "--headless=new",
        "--disable-gpu",
        "--no-sandbox",
        "--no-pdf-header-footer",
        f"--print-to-pdf={pdf_path}",
        html_path.as_uri(),
    ]
    res = subprocess.run(cmd, capture_output=True, text=True)
    if res.returncode != 0 or not pdf_path.exists():
        print(res.stdout, res.stderr, file=sys.stderr)
        raise RuntimeError(f"Chrome PDF compilation failed (rc={res.returncode})")


def normalize_ws(text: str) -> str:
    return re.sub(r"\s+", " ", text).strip()


def resolve_section_pages(pdf_path: Path) -> Dict[str, int]:
    """Scan pages (skipping cover page 1 and TOC page 2) to find exact 1-based page numbers."""
    reader = PdfReader(str(pdf_path))
    page_texts: List[str] = [normalize_ws(p.extract_text() or "") for p in reader.pages]

    page_map: Dict[str, int] = {}
    # Start searching from page index 2 (page 3) to avoid matching the TOC itself
    last_found_idx = 2
    for sec_id, title, _level in TOC_ENTRIES:
        target = normalize_ws(title)
        found_page = None
        for idx in range(last_found_idx, len(page_texts)):
            if target in page_texts[idx]:
                found_page = idx + 1
                last_found_idx = idx
                break
        if found_page is None:
            # Fallback: search from page 3 onwards
            for idx in range(2, len(page_texts)):
                if target in page_texts[idx]:
                    found_page = idx + 1
                    break
        if found_page is None:
            raise RuntimeError(f"Could not locate heading in PDF: {title}")
        page_map[sec_id] = found_page
    return page_map


def inject_outlines(raw_pdf: Path, final_pdf: Path, page_map: Dict[str, int]) -> None:
    reader = PdfReader(str(raw_pdf))
    writer = PdfWriter()
    writer.append(reader)

    # Add Cover & TOC bookmarks first
    writer.add_outline_item(title="Portada", page_number=0)
    writer.add_outline_item(title="Índice General", page_number=1)

    current_parent = None
    for sec_id, title, level in TOC_ENTRIES:
        page_index = page_map[sec_id] - 1  # 0-based
        if level == 1:
            current_parent = writer.add_outline_item(title=title, page_number=page_index)
        else:
            writer.add_outline_item(title=title, page_number=page_index, parent=current_parent)

    writer.add_metadata(
        {
            "/Title": "Arquitectura Técnica de Store Platform",
            "/Author": "Store Platform Engineering",
            "/Subject": "Documentación Técnica — Contract-First, OpenSpec, Spring Boot 3.4, Kafka KRaft & React 19",
            "/Creator": "store-specs/docs/generate_tech_pdf.py",
        }
    )

    with final_pdf.open("wb") as f:
        writer.write(f)


def main() -> None:
    DOCS_DIR.mkdir(parents=True, exist_ok=True)

    # Pass 1: Render with placeholder page numbers to measure exact layout
    HTML_PATH.write_text(build_html({}), encoding="utf-8")
    compile_chrome_pdf(HTML_PATH, RAW_PDF_PATH)
    page_map = resolve_section_pages(RAW_PDF_PATH)

    # Pass 2: Re-render HTML with exact resolved page numbers
    HTML_PATH.write_text(build_html(page_map), encoding="utf-8")
    compile_chrome_pdf(HTML_PATH, RAW_PDF_PATH)

    # Verify page numbers didn't shift in Pass 2
    page_map_final = resolve_section_pages(RAW_PDF_PATH)
    if page_map_final != page_map:
        HTML_PATH.write_text(build_html(page_map_final), encoding="utf-8")
        compile_chrome_pdf(HTML_PATH, RAW_PDF_PATH)
        page_map_final = resolve_section_pages(RAW_PDF_PATH)

    # Inject hierarchical PDF Outlines (sidebar bookmarks)
    inject_outlines(RAW_PDF_PATH, FINAL_PDF_PATH, page_map_final)
    RAW_PDF_PATH.unlink(missing_ok=True)

    reader = PdfReader(str(FINAL_PDF_PATH))
    print(f"Generated {FINAL_PDF_PATH} ({len(reader.pages)} pages, {len(TOC_ENTRIES) + 2} outline entries)")
    for sec_id, title, _ in TOC_ENTRIES:
        print(f"  p.{page_map_final[sec_id]:>2}  {title}")


if __name__ == "__main__":
    main()
