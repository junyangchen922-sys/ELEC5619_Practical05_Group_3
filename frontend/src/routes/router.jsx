import { HomePage } from '../pages/HomePage'
import { ExplorePage } from '../pages/ExplorePage'
import { createBrowserRouter, Navigate } from 'react-router-dom'
import { SharedAlbumPage } from '../pages/SharedAlbumPage'
import { AccountPage } from '../account/AccountPage'
import { AppLayout } from '../layouts/AppLayout'
import { ItineraryPage } from '../pages/ItineraryPage'
import { LoginPage } from '../pages/LoginPage'
import { RegisterPage } from '../pages/RegisterPage'
import { NotFoundPage } from '../pages/NotFoundPage'
import { TripDetailPage } from '../pages/TripDetailPage'
import { TripListPage } from '../pages/TripListPage'
import { CreateTripPage } from '../pages/CreateTripPage'
import { ExpensesPage } from '../pages/ExpensesPage'
import { BudgetPage } from '../pages/BudgetPage'
import { SettlementPage } from '../pages/SettlementPage'
import { MapPage } from '../pages/MapPage'
import JoinTripPage from "../pages/JoinTripPage";

export const router = createBrowserRouter([
  {
    path: '/login',
    element: <LoginPage />,
  },
  {
    path: '/register',
    element: <RegisterPage />,
  },
  {
    element: <AppLayout />,
    children: [
      { path: '/explore', element: <Navigate to="/#explore" replace /> },
      { path: '/trips/:tripId/draft', element: <ItineraryPage /> },
      { path: '/trips/:tripId/review', element: <ItineraryPage /> },
      { path: '/trips/:tripId/album', element: <SharedAlbumPage /> },
      { path: '/account', element: <AccountPage /> },
      {
        path: '/',
        element: <HomePage />,
      },
      {
        path: '/trips',
        element: <TripListPage />,
      },
      {
        path: '/trips/new',
        element: <CreateTripPage />,
      },
      {
        path: '/trips/:tripId',
        element: <TripDetailPage />,
      },
      {
        path: '/trips/:tripId/itinerary',
        element: <ItineraryPage />,
      },
      {
        path: '/trips/:tripId/map',
        element: <MapPage />,
      },
      {
        path: '/trips/:tripId/expenses',
        element: <ExpensesPage />,
      },
      {
        path: '/trips/:tripId/budget',
        element: <BudgetPage />,
      },
      {
        path: '/trips/:tripId/expenses/settlement',
        element: <SettlementPage />,
      },
      {
        path: '/trips/:tripId/members',
        element: <TripDetailPage />,
      },
      {
        path: '*',
        element: <NotFoundPage />,
      },
      {
        path: "/invitations/:token",
        element: <JoinTripPage />,

      },
    ],
  },
])
