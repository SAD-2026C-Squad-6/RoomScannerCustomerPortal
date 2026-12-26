import { useState } from 'react'
import { CATEGORIES } from '../constants/feedbackOptions'
import { countWords, findErrors, toFormValues, withStars } from '../utils/reviewRules'

// Hook layer (FE-L03): the values and rules of the review form. No API call, nothing shared: the values live here and
// are gone when the customer leaves. `review`: the saved review to edit, or nothing for a new one.
// The messages show from the first validate() on. Each one goes away when its field is fixed.

const REFUSED = {
  overall: 'Please check the overall rating.',
  comment: 'Please check your comment.',
  ...Object.fromEntries(CATEGORIES.map(({ key, label }) => [key, `Please check your rating for ${label}.`])),
}

// The backend names a category "service" or "subcategories.service.stars": both are the field "service".
const fieldOf = (name = '') => name.split('.').find((part) => part in REFUSED)

export function useReviewForm(review) {
  const [values, setValues] = useState(() => toFormValues(review))
  const [isChecked, setIsChecked] = useState(false) // the customer has pressed Submit
  const [refused, setRefused] = useState({}) // fields that the backend refused, until they change

  // `change` gets the field's current value and gives the new one.
  const update = (field, change) => {
    setValues((current) => ({ ...current, [field]: change(current[field]) }))
    setRefused(({ [field]: _fixed, ...others }) => others)
  }

  const toggle = (options, code) =>
    options.includes(code) ? options.filter((option) => option !== code) : [...options, code]

  return {
    values,
    errors: { ...refused, ...(isChecked && findErrors(values)) },
    wordCount: countWords(values.comment),
    setOverall: (stars) => update('overall', () => stars),
    setStars: (category, stars) => update(category, (rating) => withStars(rating, stars)),
    toggleOption: (category, code) =>
      update(category, (rating) => ({ ...rating, feedbackOptions: toggle(rating.feedbackOptions, code) })),
    setComment: (comment) => update('comment', () => comment),

    // Shows what is missing. true: the review can be sent.
    validate: () => {
      setIsChecked(true)
      return Object.keys(findErrors(values)).length === 0
    },

    // `details` of a 400: [{ field, issue }]. false when none of them is a field of this form.
    showFieldErrors: (details) => {
      const fields = details.map(({ field }) => fieldOf(field)).filter(Boolean)
      setRefused(Object.fromEntries(fields.map((field) => [field, REFUSED[field]])))
      return fields.length > 0
    },
  }
}
