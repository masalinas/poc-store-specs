import { execFileSync } from 'node:child_process';
import { mkdirSync } from 'node:fs';
import { resolve } from 'node:path';

const rootDir = resolve(import.meta.dirname, '..');
const generatedDir = resolve(rootDir, 'src/generated');
mkdirSync(generatedDir, { recursive: true });

const productSpec =
  process.env.PRODUCT_OPENAPI_SPEC ||
  resolve(rootDir, '../store-specs/contracts/product/openapi.yaml');
const stockSpec =
  process.env.STOCK_OPENAPI_SPEC ||
  resolve(rootDir, '../store-specs/contracts/stock/openapi.yaml');

const bin = resolve(
  rootDir,
  process.platform === 'win32'
    ? 'node_modules/.bin/openapi-typescript.cmd'
    : 'node_modules/.bin/openapi-typescript',
);

execFileSync(bin, [productSpec, '-o', resolve(generatedDir, 'product-api.d.ts')], {
  stdio: 'inherit',
});
execFileSync(bin, [stockSpec, '-o', resolve(generatedDir, 'stock-api.d.ts')], {
  stdio: 'inherit',
});
