import { HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpRequest } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { Observable, catchError, throwError } from 'rxjs';
import { AuthService } from './entrada/logado/auth-service';

export function WithCredentialsInterceptor(req: HttpRequest<unknown>, next: HttpHandlerFn): Observable<HttpEvent<any>> {
  const authService = inject(AuthService);
  const router = inject(Router);

  const clonedRequest = req.clone({
      withCredentials: true
  });
  return next(clonedRequest).pipe(
    catchError((erro: HttpErrorResponse) => {
      // Sessão vencida ou inválida (ex.: token de 1h expirou): limpa o login salvo e volta para a tela de login,
      // em vez de deixar as telas mostrando "Erro ao carregar".
      const naoAutorizado = erro.status === 401 || erro.status === 403;
      const ehLogin = req.url.includes('/auth/');
      if (naoAutorizado && !ehLogin && authService.isLoggedIn()) {
        authService.removeToken();
        router.navigate(['/login']);
      }
      return throwError(() => erro);
    })
  );
}
