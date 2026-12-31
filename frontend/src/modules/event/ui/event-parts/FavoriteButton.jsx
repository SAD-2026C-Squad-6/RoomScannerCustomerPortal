import { Button } from '../../../../shared/ui'
import { useFavorite } from '../../hooks/useFavorite'

// "Favourite" / "Favourited" for one event, with its own error message. Used by the list and the details page.
// It is off while the backend is saving, and changes only when the page passes the new `event.isFavorite`.
export function FavoriteButton({ event, onChange, onGone, onPremiumRequired }) {
  const { toggle, isSaving, errorMessage } = useFavorite({ onChange, onGone, onPremiumRequired })
  const text = event.isFavorite ? 'Favourited' : 'Favourite'

  return (
    <div className="flex flex-col gap-1">
      <Button
        variant={event.isFavorite ? 'primary' : 'secondary'}
        onClick={() => toggle(event)}
        disabled={isSaving}
        aria-label={`${text}: ${event.name}`}
      >
        {text}
      </Button>
      {errorMessage && <p role="alert" className="m-0 text-sm text-danger">{errorMessage}</p>}
    </div>
  )
}
