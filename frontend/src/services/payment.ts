import { PaymobPaymentInitiation, Order } from '@/types';
import { isMockPaymentFallbackEnabled } from '@/config/payments';
import { requestApi, getAccessToken } from './api';

export interface InitiatePaymentParams {
  order: Order;
  customerEmail?: string;
  isAuthenticated?: boolean;
}

export const paymentService = {
  /**
   * Requests Paymob Hosted Checkout initiation.
   * Calls backend /api/payments/paymob/initiate.
   * Never falls back to the local simulator in production.
   */
  async initiatePaymobPayment(params: InitiatePaymentParams): Promise<PaymobPaymentInitiation> {
    const { order, customerEmail, isAuthenticated } = params;
    const isAuth = isAuthenticated ?? Boolean(getAccessToken());

    try {
      const response = await requestApi<PaymobPaymentInitiation>('/payments/paymob/initiate', {
        method: 'POST',
        body: JSON.stringify({
          orderId: order.orderId,
          orderNumber: order.orderNumber,
          amountCents: Math.round(order.totalAmount * 100),
          customerName: order.customerName,
          customerPhone: order.customerPhone,
          customerEmail: customerEmail || 'customer@varellion.luxury',
          shippingGovernorate: order.shippingGovernorate,
          shippingCityArea: order.shippingCityArea,
          shippingDetailedAddress: order.shippingDetailedAddress,
        }),
        ...(!isAuth ? { skipAuth: true } : {}),
      });

      return response;
    } catch (backendError) {
      if (!isMockPaymentFallbackEnabled()) {
        throw backendError instanceof Error
          ? backendError
          : new Error('بوابة الدفع الإلكتروني غير متاحة حالياً. يمكنك إتمام الطلب بالدفع عند الاستلام.');
      }

      console.warn(
        '[paymentService] Live Paymob backend gateway unavailable, routing to development simulator:',
        backendError
      );

      // Simulation Route strictly for non-production offline/test usage
      const simulatedUrl = `/checkout/mock-paymob?orderNumber=${encodeURIComponent(
        order.orderNumber
      )}&amount=${encodeURIComponent(order.totalAmount.toString())}&customerName=${encodeURIComponent(
        order.customerName
      )}`;

      return {
        paymentUrl: simulatedUrl,
        transactionId: `txn_sim_${Date.now()}`,
        orderId: order.orderId,
        orderNumber: order.orderNumber,
      };
    }
  },
};
