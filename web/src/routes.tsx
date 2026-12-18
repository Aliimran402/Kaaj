import type { RouteObject } from 'react-router';
import { AppLayout } from './components/AppLayout';
import { LoginPage } from './features/auth/LoginPage';
import { RegisterPage } from './features/auth/RegisterPage';
import { GuestOnly, RequireRole } from './features/auth/RequireRole';
import { VerifyPage } from './features/auth/VerifyPage';
import { NotFoundPage } from './features/errors/NotFoundPage';
import { RouteError } from './features/errors/RouteError';
import { HomePage } from './features/home/HomePage';

// Employer and admin pages go under <RequireRole roles={[...]} /> and load lazily, so job seekers'
// first load stays small: { path: 'employer', lazy: () => import('./features/...').then((m) => ({ Component: m.Page })) }
export const routes: RouteObject[] = [
  {
    element: <AppLayout />,
    ErrorBoundary: RouteError,
    children: [
      { index: true, element: <HomePage /> },
      {
        element: <GuestOnly />,
        children: [
          { path: 'login', element: <LoginPage /> },
          { path: 'register', element: <RegisterPage /> },
          { path: 'verify', element: <VerifyPage /> },
        ],
      },
      // M1-2 Job seeker profile
      {
        element: <RequireRole roles={['SEEKER']} />,
        children: [
          {
            path: 'seeker/offer-check',
            lazy: () => import('./features/offer-check/OfferCheckPage').then((m) => ({ Component: m.OfferCheckPage })),
          },
          {
            path: 'seeker/profile',
            lazy: () =>
              import('./features/seeker-profile/SeekerProfilePage').then((m) => ({ Component: m.SeekerProfilePage })),
          },
          // M3-3 AI voice profile
          {
            path: 'seeker/profile/voice',
            lazy: () => import('./features/voice-profile/VoiceProfilePage').then((m) => ({ Component: m.VoiceProfilePage })),
          },
          {
            path: 'seeker/profile/edit',
            lazy: () =>
              import('./features/seeker-profile/EditSeekerProfilePage').then((m) => ({
                Component: m.EditSeekerProfilePage,
              })),
          },
          // M2-2 One-click apply and tracking
          {
            path: 'seeker/applications',
            lazy: () =>
              import('./features/applications/MyApplicationsPage').then((m) => ({ Component: m.MyApplicationsPage })),
          },
          // M1-1 Skill certification and document verification
          {
            path: 'seeker/documents',
            lazy: () => import('./features/documents/MyDocumentsPage').then((m) => ({ Component: m.MyDocumentsPage })),
          },
          // M2-1 Saved jobs
          {
            path: 'seeker/saved-jobs',
            lazy: () => import('./features/jobs/SavedJobsPage').then((m) => ({ Component: m.SavedJobsPage })),
          },
        ],
      },
      // M1-3 Employer profile and verification
      {
        element: <RequireRole roles={['EMPLOYER']} />,
        children: [
          {
            path: 'employer/profile',
            lazy: () =>
              import('./features/employer-profile/EmployerProfilePage').then((m) => ({ Component: m.EmployerProfilePage })),
          },
          // M2-3 Post and manage jobs
          {
            path: 'employer/jobs',
            lazy: () => import('./features/employer-jobs/MyJobsPage').then((m) => ({ Component: m.MyJobsPage })),
          },
          {
            path: 'employer/jobs/new',
            lazy: () => import('./features/employer-jobs/JobFormPage').then((m) => ({ Component: m.JobFormPage })),
          },
          {
            path: 'employer/jobs/:id',
            lazy: () => import('./features/employer-jobs/JobDetailPage').then((m) => ({ Component: m.JobDetailPage })),
          },
          // M2-2 One-click apply and tracking: the applicants of a post
          {
            path: 'employer/jobs/:id/applicants',
            lazy: () => import('./features/applications/ApplicantsPage').then((m) => ({ Component: m.ApplicantsPage })),
          },
          {
            path: 'employer/jobs/:id/edit',
            lazy: () => import('./features/employer-jobs/JobFormPage').then((m) => ({ Component: m.JobFormPage })),
          },
        ],
      },
      {
        element: <RequireRole roles={['ADMIN']} />,
        children: [
          {
            path: 'admin/verification',
            lazy: () =>
              import('./features/admin-verification/AdminVerificationPage').then((m) => ({
                Component: m.AdminVerificationPage,
              })),
          },
          {
            path: 'admin/documents',
            lazy: () =>
              import('./features/admin-documents/AdminDocumentsPage').then((m) => ({ Component: m.AdminDocumentsPage })),
          },
          // M3-6 Scam screening and moderation: posts that screening held back, and reported posts
          {
            path: 'admin/cases',
            lazy: () => import('./features/admin-trust/AdminCasesPage').then((m) => ({ Component: m.AdminCasesPage })),
          },
          // Job seeker and employer accounts: deleting one removes everything that belongs to it
          {
            path: 'admin/users',
            lazy: () => import('./features/admin-users/AdminUsersPage').then((m) => ({ Component: m.AdminUsersPage })),
          },
        ],
      },
      // M3-4 Messages and notifications: job seekers and employers
      {
        element: <RequireRole roles={['SEEKER', 'EMPLOYER']} />,
        children: [
          {
            path: 'notifications',
            lazy: () => import('./features/messaging/NotificationsPage').then((m) => ({ Component: m.NotificationsPage })),
          },
          {
            path: 'messages',
            lazy: () => import('./features/messaging/MessagesPage').then((m) => ({ Component: m.MessagesPage })),
          },
          {
            path: 'messages/:id',
            lazy: () => import('./features/messaging/MessagesPage').then((m) => ({ Component: m.MessagesPage })),
          },
        ],
      },
      // M2-1 Job search and filters, open to everyone
      {
        path: 'jobs',
        lazy: () => import('./features/jobs/SearchJobsPage').then((m) => ({ Component: m.SearchJobsPage })),
      },
      // M2-3: a live job post, open to everyone (job seekers find it through search, M2-1)
      {
        path: 'jobs/:id',
        lazy: () => import('./features/jobs/PublicJobPage').then((m) => ({ Component: m.PublicJobPage })),
      },
      {
        path: 'businesses/:id',
        lazy: () => import('./features/reviews/BusinessPage').then((m) => ({ Component: m.BusinessPage })),
      },
      { path: '*', element: <NotFoundPage /> },
    ],
  },
];
