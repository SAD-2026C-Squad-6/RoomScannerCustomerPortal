import { useEffect, useState } from 'react'
import { providerService } from '../services/providerService'

// Hook layer (FE-L03): loads the provider's rating statistics. The same answer also brings the 20 newest reviews
// (`ratings.comments`); loadMoreReviews() adds the next 20 to them.

const INITIAL = { ratings: null, status: 'loading', errorMessage: null }

export function useProviderRatings(providerId) {
  const [state, setState] = useState(INITIAL)
  const [reloadKey, setReloadKey] = useState(0) // bump to ask again ("Try again")
  const [more, setMore] = useState({ isLoading: false, errorMessage: null }) // the "Load more reviews" request

  // `ignore` drops the answer when the customer has already left the page.
  useEffect(() => {
    let ignore = false
    providerService
      .getRatings(providerId)
      .then((ratings) => !ignore && setState({ ratings, status: 'success', errorMessage: null }))
      .catch((error) => !ignore && setState({ ratings: null, status: 'error', errorMessage: error.message }))
    return () => {
      ignore = true
    }
  }, [providerId, reloadKey])

  const reload = () => {
    setState(INITIAL)
    setReloadKey((key) => key + 1)
  }

  // Replaces the statistics and the reviews with the newest ones.
  const loadFirstReviews = async () => {
    try {
      const ratings = await providerService.getRatings(providerId)
      setState({ ratings, status: 'success', errorMessage: null })
      setMore({ isLoading: false, errorMessage: null })
    } catch (error) {
      setMore({ isLoading: false, errorMessage: error.message })
    }
  }

  // When a review was added or changed in the meantime, the backend answers COMMENTS_CHANGED. The list then starts
  // again from the first 20 (agreed with Team 11), so old and new reviews never mix.
  const loadMoreReviews = async () => {
    setMore({ isLoading: true, errorMessage: null })
    try {
      const page = await providerService.getRatings(providerId, state.ratings.commentsCursor)
      setState((current) => ({
        ...current,
        ratings: {
          ...current.ratings,
          comments: [...current.ratings.comments, ...page.comments],
          commentsCursor: page.commentsCursor,
        },
      }))
      setMore({ isLoading: false, errorMessage: null })
    } catch (error) {
      if (error.code === 'COMMENTS_CHANGED') await loadFirstReviews()
      else setMore({ isLoading: false, errorMessage: error.message })
    }
  }

  return { ...state, reload, loadMoreReviews, isLoadingMore: more.isLoading, moreErrorMessage: more.errorMessage }
}
