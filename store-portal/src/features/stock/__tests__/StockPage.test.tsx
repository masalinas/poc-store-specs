import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ApiProblemError } from '../../../api/httpClient';
import { productsApi } from '../../../api/productsApi';
import { stockApi, type StockPage as StockPageData } from '../../../api/stockApi';
import { StockPage } from '../StockPage';

const sampleStockPage: StockPageData = {
  items: [
    {
      stockId: 10,
      quantity: 25.5,
      lot: 'LOT-2026-01',
      expirationDate: '2027-06-30',
      product: {
        productId: 1,
        code: 'PROD-001',
        description: 'Organic Whole Milk 1L',
        active: true,
      },
    },
  ],
  page: 0,
  size: 10,
  totalElements: 1,
  totalPages: 1,
};

describe('StockPage', () => {
  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('lists enriched stock lines and applies lot/expiration filters', async () => {
    const user = userEvent.setup();
    const listSpy = vi.spyOn(stockApi, 'listStock').mockResolvedValue(sampleStockPage);

    render(<StockPage />);

    expect(await screen.findByText('PROD-001')).toBeInTheDocument();
    expect(screen.getByText('LOT-2026-01')).toBeInTheDocument();
    expect(screen.getByText('25.5')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/^lot$/i), 'LOT-2026-01');
    await user.click(screen.getByRole('button', { name: /apply filters/i }));

    await waitFor(() => {
      expect(listSpy).toHaveBeenCalledWith({
        productId: undefined,
        lot: 'LOT-2026-01',
        expirationDate: undefined,
        page: 0,
        size: 10,
      });
    });
  });

  it('submits async ADD, polls PENDING to COMPLETED, and refreshes stock table', async () => {
    const user = userEvent.setup();
    const listSpy = vi.spyOn(stockApi, 'listStock').mockResolvedValue(sampleStockPage);
    vi.spyOn(productsApi, 'listProducts').mockResolvedValue({
      items: [{ productId: 1, code: 'PROD-001', description: 'Organic Whole Milk 1L', active: true }],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
    });
    vi.spyOn(stockApi, 'addStock').mockResolvedValue({
      operationId: '550e8400-e29b-41d4-a716-446655440000',
      status: 'ACCEPTED',
      acceptedAt: '2026-12-12T22:30:00Z',
    });
    vi.spyOn(stockApi, 'getOperationStatus').mockResolvedValue({
      operationId: '550e8400-e29b-41d4-a716-446655440000',
      operationType: 'ADD',
      status: 'COMPLETED',
      productId: 1,
      quantity: 5,
      lot: null,
      expirationDate: null,
      stockId: 10,
      errorCode: null,
      errorDetail: null,
      createdAt: '2026-12-12T22:30:00Z',
      updatedAt: '2026-12-12T22:30:01Z',
    });

    render(<StockPage />);
    await screen.findByText('PROD-001');

    await user.click(screen.getByRole('button', { name: /\+ add stock/i }));
    await user.selectOptions(await screen.findByLabelText(/^product$/i), '1');
    await user.type(screen.getByLabelText(/^quantity$/i), '5');
    await user.click(screen.getByRole('button', { name: /submit add/i }));

    expect(await screen.findByText('COMPLETED')).toBeInTheDocument();
    await waitFor(() => expect(listSpy).toHaveBeenCalledTimes(2));
  });

  it('displays FAILED business errorCode and errorDetail on REMOVE failure', async () => {
    const user = userEvent.setup();
    vi.spyOn(stockApi, 'listStock').mockResolvedValue(sampleStockPage);
    vi.spyOn(productsApi, 'listProducts').mockResolvedValue({
      items: [{ productId: 1, code: 'PROD-001', description: 'Organic Whole Milk 1L', active: true }],
      page: 0,
      size: 100,
      totalElements: 1,
      totalPages: 1,
    });
    vi.spyOn(stockApi, 'removeStock').mockResolvedValue({
      operationId: '660e8400-e29b-41d4-a716-446655440000',
      status: 'ACCEPTED',
      acceptedAt: '2026-12-12T22:30:00Z',
    });
    vi.spyOn(stockApi, 'getOperationStatus').mockResolvedValue({
      operationId: '660e8400-e29b-41d4-a716-446655440000',
      operationType: 'REMOVE',
      status: 'FAILED',
      productId: 1,
      quantity: 99,
      lot: 'LOT-2026-01',
      expirationDate: '2027-06-30',
      stockId: null,
      errorCode: 'INSUFFICIENT_STOCK',
      errorDetail: 'Insufficient stock quantity available.',
      createdAt: '2026-12-12T22:30:00Z',
      updatedAt: '2026-12-12T22:30:01Z',
    });

    render(<StockPage />);
    await screen.findByText('PROD-001');

    // Use row-level quick "- Remove" action (pre-fills productId, lot, expirationDate)
    await user.click(screen.getByRole('button', { name: /^- remove$/i }));
    await user.type(screen.getByLabelText(/^quantity$/i), '99');
    await user.click(screen.getByRole('button', { name: /submit remove/i }));

    expect(await screen.findByText('INSUFFICIENT_STOCK')).toBeInTheDocument();
    expect(screen.getAllByText(/Insufficient stock quantity available\./).length).toBeGreaterThanOrEqual(1);
  });

  it('shows 503 error banner with Retry button when store-stock returns 503', async () => {
    const user = userEvent.setup();
    const listSpy = vi
      .spyOn(stockApi, 'listStock')
      .mockRejectedValueOnce(
        new ApiProblemError({
          status: 503,
          title: 'Service Unavailable',
          detail: 'store-product is unavailable',
        }),
      )
      .mockResolvedValueOnce(sampleStockPage);

    render(<StockPage />);

    expect(await screen.findByText('store-product is unavailable')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: /^retry$/i }));

    expect(await screen.findByText('PROD-001')).toBeInTheDocument();
    expect(listSpy).toHaveBeenCalledTimes(2);
  });
});
