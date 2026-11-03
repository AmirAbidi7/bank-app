import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';

import { AdminService } from './admin-service';

describe('AdminService', () => {
  let service: AdminService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()],
    });
    service = TestBed.inject(AdminService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('should fetch transfers filtered by status', () => {
    service.getTransfers({ status: 'FRAUD_BLOCKED' }).subscribe();

    const req = httpMock.expectOne((r) => r.url === '/api/admin/transfers');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('status')).toBe('FRAUD_BLOCKED');
    req.flush({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true, last: true });
  });

  it('should fetch transfers filtered by account id', () => {
    service.getTransfers({ accountId: '00000000-0000-0000-0000-000000000001' }).subscribe();

    const req = httpMock.expectOne((r) => r.url === '/api/admin/transfers');
    expect(req.request.method).toBe('GET');
    expect(req.request.params.get('accountId')).toBe('00000000-0000-0000-0000-000000000001');
    req.flush({ content: [], totalElements: 0, totalPages: 0, number: 0, size: 20, first: true, last: true });
  });

  it('should clear account review', () => {
    service.clearReview('00000000-0000-0000-0000-000000000002').subscribe();

    const req = httpMock.expectOne(
      (r) => r.url === '/api/admin/accounts/00000000-0000-0000-0000-000000000002/clear-review',
    );
    expect(req.request.method).toBe('POST');
    req.flush({});
  });
});
