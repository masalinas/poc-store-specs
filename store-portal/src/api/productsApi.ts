import type { components } from '../generated/product-api';
import { buildQueryString, requestJson } from './httpClient';

export type Product = components['schemas']['Product'];
export type ProductPage = components['schemas']['ProductPage'];
export type CreateProductRequest = components['schemas']['CreateProductRequest'];
export type UpdateProductRequest = components['schemas']['UpdateProductRequest'];

export interface ListProductsParams {
  page?: number;
  size?: number;
  active?: boolean;
}

export const productsApi = {
  listProducts(params: ListProductsParams = {}): Promise<ProductPage> {
    const qs = buildQueryString({
      page: params.page ?? 0,
      size: params.size ?? 20,
      active: params.active,
    });
    return requestJson<ProductPage>(`/api/v1/products${qs}`);
  },

  getProductById(productId: number): Promise<Product> {
    return requestJson<Product>(`/api/v1/products/${productId}`);
  },

  createProduct(payload: CreateProductRequest): Promise<Product> {
    return requestJson<Product>('/api/v1/products', {
      method: 'POST',
      body: JSON.stringify(payload),
    });
  },

  updateProduct(productId: number, payload: UpdateProductRequest): Promise<Product> {
    return requestJson<Product>(`/api/v1/products/${productId}`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    });
  },

  deleteProduct(productId: number): Promise<void> {
    return requestJson<void>(`/api/v1/products/${productId}`, {
      method: 'DELETE',
    });
  },
};
