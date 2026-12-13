import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiProblemError } from '../../../api/httpClient';
import { productsApi, type ProductPage } from '../../../api/productsApi';
import { ProductsPage } from '../ProductsPage';

const samplePage: ProductPage = {
  items: [
    { productId: 1, code: 'PROD-001', description: 'Organic Milk', active: true },
    { productId: 2, code: 'PROD-002', description: 'Old Bread', active: false },
  ],
  page: 0,
  size: 10,
  totalElements: 2,
  totalPages: 1,
};

describe('ProductsPage', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('lists products and filters by active status', async () => {
    const user = userEvent.setup();
    const listSpy = vi.spyOn(productsApi, 'listProducts').mockResolvedValue(samplePage);

    render(<ProductsPage />);

    expect(await screen.findByText('PROD-001')).toBeInTheDocument();
    expect(screen.getByText('PROD-002')).toBeInTheDocument();
    expect(listSpy).toHaveBeenCalledWith({ page: 0, size: 10, active: undefined });

    await user.click(screen.getByRole('button', { name: /^active$/i }));

    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledWith({ page: 0, size: 10, active: true });
    });
  });

  it('displays 409 ProblemDetail inline when creating a duplicate code and keeps modal open', async () => {
    const user = userEvent.setup();
    vi.spyOn(productsApi, 'listProducts').mockResolvedValue(samplePage);
    vi.spyOn(productsApi, 'createProduct').mockRejectedValue(
      new ApiProblemError({
        status: 409,
        title: 'Conflict',
        detail: 'Product code PROD-001 already exists.',
      }),
    );

    render(<ProductsPage />);
    await screen.findByText('PROD-001');

    await user.click(screen.getByRole('button', { name: /\+ new product/i }));
    await user.type(screen.getByLabelText(/^code$/i), 'PROD-001');
    await user.type(screen.getByLabelText(/^description$/i), 'Duplicate');
    await user.click(screen.getByRole('button', { name: /create product/i }));

    expect(await screen.findByText('Product code PROD-001 already exists.')).toBeInTheDocument();
    expect(screen.getByRole('dialog')).toBeInTheDocument();
  });

  it('supports soft-delete (deactivate) and reactivation', async () => {
    const user = userEvent.setup();
    vi.spyOn(productsApi, 'listProducts').mockResolvedValue(samplePage);
    const deleteSpy = vi.spyOn(productsApi, 'deleteProduct').mockResolvedValue(undefined);
    const updateSpy = vi.spyOn(productsApi, 'updateProduct').mockResolvedValue({
      productId: 2,
      code: 'PROD-002',
      description: 'Old Bread',
      active: true,
    });

    render(<ProductsPage />);
    await screen.findByText('PROD-001');

    await user.click(screen.getByRole('button', { name: /^deactivate$/i }));
    await waitFor(() => expect(deleteSpy).toHaveBeenCalledWith(1));

    await user.click(screen.getByRole('button', { name: /^reactivate$/i }));
    await waitFor(() =>
      expect(updateSpy).toHaveBeenCalledWith(2, {
        code: 'PROD-002',
        description: 'Old Bread',
        active: true,
      }),
    );
  });
});
