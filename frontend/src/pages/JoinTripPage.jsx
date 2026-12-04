import { notifyTripUpdated } from '../trips/tripRefresh'
import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import { apiClient } from '../api/httpClient'
import { ArrowRight, CalendarBlank, MapPin, LinkBreak, SignIn, CircleNotch, Info, Mountains } from '@phosphor-icons/react'

import { personalBudgetError } from './budgetAllocations'

function formatDate(dateString) {
  if (!dateString) {
    return ''
  }

  return new Intl.DateTimeFormat('en-AU', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  }).format(new Date(`${dateString}T00:00:00`))
}

function JoinTripPage() {
  const { token } = useParams();
  const navigate = useNavigate();

  const [status, setStatus] = useState("loading");
  const [message, setMessage] = useState("Checking invitation...");
  const [preview, setPreview] = useState(null)
  const [personalBudget, setPersonalBudget] = useState('')
  const [error, setError] = useState('')
  const [isSubmitting, setIsSubmitting] = useState(false)

  useEffect(() => {
    let isMounted = true;

    const loadInvitation = async () => {
      if (!token) {
        setStatus("unavailable");
        setMessage("Invalid invitation link.");
        return;
      }

      try {
        const result = await apiClient.get(
          `/invitations/${encodeURIComponent(token)}`
        );

        if (!isMounted) {
          return;
        }

        const invitation = result.data;

        if (!invitation?.tripId) {
          setStatus("error");
          setMessage("Unable to load this invitation.");
          return;
        }

        if (invitation.alreadyMember) {
          navigate(`/trips/${invitation.tripId}`, {
            replace: true,
          });
          return;
        }

        setPreview(invitation);
        setStatus("ready");
        setMessage("");
      } catch (err) {
        if (!isMounted) {
          return;
        }

        if (err.status === 401) {
          setStatus("unauthenticated");
          setMessage("Please log in before joining this trip.");
          return;
        }

        setStatus([400, 404, 410].includes(err.status) ? "unavailable" : "error");
        setMessage(
          err.message ||
            "This invitation is invalid or no longer available."
        );
      }
    };

    loadInvitation();

    return () => {
      isMounted = false;
    };
  }, [token, navigate]);

  const handleJoin = async (event) => {
    event.preventDefault();
    setError("");

    const budgetError = personalBudgetError(personalBudget)
    if (budgetError) {
      setError(budgetError)
      return
    }
    const budget = Number(personalBudget);

    setIsSubmitting(true);

    try {
      const result = await apiClient.post(
        `/invitations/${encodeURIComponent(token)}/redeem`,
        {
          personalBudget: budget,
        }
      );

      const tripId = result.data?.id;

      if (!tripId) {
        setError("Unable to open the joined trip.");
        return;
      }

      notifyTripUpdated(tripId)
      navigate(`/trips/${tripId}`, {
        replace: true,
      });
    } catch (err) {
      if (err.status === 401) {
        setStatus("unauthenticated");
        setMessage("Please log in before joining this trip.");
        return;
      }

      setError(
        err.message ||
          "Unable to join the trip right now. Please try again."
      );
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleLogin = () => {
    navigate("/login", {
      state: {
        redirectTo: `/invitations/${token}`,
      },
    });
  };

  const handleRegister = () => {
    navigate("/register", {
      state: {
        redirectTo: `/invitations/${token}`,
      },
    });
  };

  const unavailable = status === 'unavailable'
  const StateIcon = unavailable ? LinkBreak : status === 'unauthenticated' ? SignIn : status === 'loading' ? CircleNotch : Info

  return (
    <section className="invitation-page" aria-labelledby="join-trip-title">
      <nav className="invitation-breadcrumb" aria-label="Breadcrumb"><Link to="/trips">My Trips</Link><span>/</span><span>Invitation</span></nav>
      <header className="invitation-heading">
        <h1 id="join-trip-title">{unavailable || status === 'error' ? 'Trip invitation' : 'Join the journey'}</h1>
        {status === 'ready' && <p>Review the trip and set your personal budget.</p>}
      </header>
      {status === 'ready' && preview ? (
        <div className="invitation-grid">
          <article className="invitation-trip" aria-label="Trip details">
            <div className="invitation-trip-art"><Mountains size={100} weight="thin" aria-hidden="true" /><span>Your next journey</span></div>
            <div className="invitation-trip-details">
              <h2>{preview.name}</h2>
              <p><MapPin size={22} aria-hidden="true" />{preview.destination}</p>
              <p><CalendarBlank size={22} aria-hidden="true" />{formatDate(preview.startDate)} – {formatDate(preview.endDate)}</p>
            </div>
          </article>
          <form className="invitation-card" onSubmit={handleJoin} noValidate aria-busy={isSubmitting}>
            <h2>You’re invited.</h2>
            <p className="invitation-intro">Join {preview.name} and plan the journey together.</p>
            <div className="invitation-budget">
              <label htmlFor="personalBudget">Your personal budget <span aria-hidden="true">*</span></label>
              <div className="invitation-money"><span>AUD</span><input id="personalBudget" name="personalBudget" type="number" min="0" step="0.01" placeholder="e.g. 1200" value={personalBudget} onChange={event => setPersonalBudget(event.target.value)} disabled={isSubmitting} required aria-invalid={Boolean(error)} aria-describedby={error ? 'budget-help budget-error' : 'budget-help'} /></div>
              <p id="budget-help">Your own spending limit for this trip. Enter 0 or more.</p>
              {error && <p id="budget-error" className="invitation-error" role="alert">{error}</p>}
            </div>
            <div className="invitation-info"><Info size={23} aria-hidden="true" /><p>Joining gives you access to the shared itinerary and trip expenses.</p></div>
            <button className="invitation-primary" type="submit" disabled={isSubmitting}>{isSubmitting ? 'Joining…' : 'Join trip'}<ArrowRight size={20} aria-hidden="true" /></button>
            <Link className="invitation-back" to="/trips">Back to My Trips</Link>
          </form>
        </div>
      ) : (
        <section className="invitation-state" aria-labelledby="join-state-title">
          <div className="invitation-state-icon"><StateIcon size={56} weight="light" aria-hidden="true" /></div>
          <p className="invitation-eyebrow">{unavailable ? 'Invitation unavailable' : status === 'unauthenticated' ? 'Trip invitation' : status === 'error' ? 'Unable to load invitation' : 'Please wait'}</p>
          <h2 id="join-state-title">{unavailable ? 'This link is no longer available.' : status === 'unauthenticated' ? 'Sign in to join the journey.' : status === 'error' ? 'We couldn’t load this invitation.' : 'Checking your invitation…'}</h2>
          <p role={unavailable || status === 'error' ? 'alert' : 'status'}>{unavailable ? 'It may have expired or been revoked. Ask a trip member to share a new invitation.' : status === 'unauthenticated' ? 'Log in or create an account to review the trip and choose your personal budget.' : message}</p>
          {status === 'unauthenticated' && <><p className="invitation-state-note">After signing in, you’ll return to this invitation.</p><div className="invitation-actions"><button className="invitation-primary" type="button" onClick={handleLogin}>Log in<ArrowRight size={20} aria-hidden="true" /></button><button className="invitation-secondary" type="button" onClick={handleRegister}>Create account</button></div></>}
          {(unavailable || status === 'error') && <Link className="invitation-primary" to="/trips">Back to My Trips<ArrowRight size={20} aria-hidden="true" /></Link>}
        </section>
      )}
    </section>
  );
}

export default JoinTripPage;
