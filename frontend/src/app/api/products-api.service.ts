import { Injectable, inject } from '@angular/core';
import {
  HttpClient,
  HttpEvent,
  HttpEventType,
  HttpParams,
  HttpResponse,
} from '@angular/common/http';
import { Observable, filter, map } from 'rxjs';
import { AppConfigService } from '../core/config/app-config.service';
import {
  AiReportResponse,
  PageResponse,
  PersonalizedInsightsResponse,
  ProductAlternativesResponse,
  ProductChatRequest,
  ProductChatResponse,
  ProductComparisonResponse,
  ProductInsights,
  ProductResponse,
  ProductSummary,
  ProductUpdateRequest,
  ProductUrlRequest,
} from '../core/models/product.model';

export interface UploadProgressEvent {
  type: 'PROGRESS' | 'RESPONSE';
  progressPercentage?: number;
  product?: ProductResponse;
  statusCode?: number;
}

@Injectable({
  providedIn: 'root',
})
export class ProductsApiService {
  private readonly http = inject(HttpClient);
  private readonly configService = inject(AppConfigService);

  private get baseUrl(): string {
    return `${this.configService.apiBaseUrl}/api/v1/products`;
  }

  getProductById(id: number): Observable<ProductResponse> {
    return this.http.get<ProductResponse>(`${this.baseUrl}/${id}`);
  }

  getProductInsights(id: number): Observable<ProductInsights> {
    return this.http.get<ProductInsights>(`${this.baseUrl}/${id}/insights`);
  }

  getPersonalizedInsights(id: number): Observable<PersonalizedInsightsResponse> {
    return this.http.get<PersonalizedInsightsResponse>(`${this.baseUrl}/${id}/personalized-insights`);
  }

  getReport(productId: number): Observable<AiReportResponse> {
    return this.http.get<AiReportResponse>(`${this.baseUrl}/${productId}/report`);
  }

  generateReport(productId: number, force = false): Observable<AiReportResponse> {
    const params = new HttpParams().set('force', force.toString());
    return this.http.post<AiReportResponse>(`${this.baseUrl}/${productId}/report`, null, { params });
  }

  chatAboutProduct(productId: number, request: ProductChatRequest): Observable<ProductChatResponse> {
    return this.http.post<ProductChatResponse>(`${this.baseUrl}/${productId}/chat`, request);
  }

  getAlternatives(productId: number, limit = 5): Observable<ProductAlternativesResponse> {
    const params = new HttpParams().set('limit', limit.toString());
    return this.http.get<ProductAlternativesResponse>(`${this.baseUrl}/${productId}/alternatives`, { params });
  }

  processBarcode(code: string): Observable<HttpResponse<ProductResponse>> {
    return this.http.post<ProductResponse>(`${this.baseUrl}/barcode/${encodeURIComponent(code)}`, null, {
      observe: 'response',
    });
  }

  processBarcodeLabelImage(code: string, imageOrImages: Blob | Blob[]): Observable<HttpResponse<ProductResponse>> {
    const formData = new FormData();
    const list = Array.isArray(imageOrImages) ? imageOrImages : [imageOrImages];
    if (list.length === 1) {
      formData.append('image', list[0], 'label.jpg');
    } else {
      list.forEach((blob, idx) => formData.append('images', blob, `label-${idx + 1}.jpg`));
    }
    return this.http.post<ProductResponse>(
      `${this.baseUrl}/barcode/${encodeURIComponent(code)}/label-image`,
      formData,
      { observe: 'response' },
    );
  }

  supplementProductLabelImages(productId: number, images: Blob[]): Observable<ProductResponse> {
    const formData = new FormData();
    if (images.length === 1) {
      formData.append('image', images[0], 'label.jpg');
    } else {
      images.forEach((blob, idx) => formData.append('images', blob, `label-${idx + 1}.jpg`));
    }
    return this.http.post<ProductResponse>(`${this.baseUrl}/${productId}/label-images`, formData);
  }

  uploadLabelImage(imageOrImages: Blob | Blob[]): Observable<UploadProgressEvent> {
    const formData = new FormData();
    const list = Array.isArray(imageOrImages) ? imageOrImages : [imageOrImages];
    if (list.length === 1) {
      formData.append('image', list[0], 'label.jpg');
    } else {
      list.forEach((blob, idx) => formData.append('images', blob, `label-${idx + 1}.jpg`));
    }

    return this.http
      .post<ProductResponse>(`${this.baseUrl}/upload-image`, formData, {
        reportProgress: true,
        observe: 'events',
      })
      .pipe(
        map((event: HttpEvent<ProductResponse>): UploadProgressEvent => {
          if (event.type === HttpEventType.UploadProgress) {
            const percentage = event.total ? Math.round((100 * event.loaded) / event.total) : 50;
            return { type: 'PROGRESS', progressPercentage: percentage };
          }
          if (event.type === HttpEventType.Response) {
            return {
              type: 'RESPONSE',
              product: event.body ?? undefined,
              statusCode: event.status,
            };
          }
          return { type: 'PROGRESS', progressPercentage: 10 };
        }),
        filter((e) => e.type === 'PROGRESS' || e.type === 'RESPONSE'),
      );
  }

  processProductUrl(url: string, refresh = false): Observable<HttpResponse<ProductResponse>> {
    const body: ProductUrlRequest = { url };
    const params = refresh ? new HttpParams().set('refresh', 'true') : undefined;
    return this.http.post<ProductResponse>(`${this.baseUrl}/url`, body, {
      params,
      observe: 'response',
    });
  }

  updateProduct(id: number, request: ProductUpdateRequest): Observable<ProductResponse> {
    return this.http.patch<ProductResponse>(`${this.baseUrl}/${id}`, request);
  }

  deleteProduct(id: number): Observable<void> {
    return this.http.delete<void>(`${this.baseUrl}/${id}`);
  }

  compareProducts(ids: number[]): Observable<ProductComparisonResponse> {
    const params = new HttpParams().set('ids', ids.join(','));
    return this.http.get<ProductComparisonResponse>(`${this.baseUrl}/compare`, { params });
  }

  searchProducts(name: string, size = 10): Observable<PageResponse<ProductSummary>> {
    const params = new HttpParams().set('name', name).set('size', size.toString());
    return this.http.get<PageResponse<ProductSummary>>(this.baseUrl, { params });
  }
}
