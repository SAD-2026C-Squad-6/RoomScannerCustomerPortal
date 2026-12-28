import { useNavigate } from 'react-router-dom'
import { ROUTES } from '../../../../shared/config/routes'
import { Button, FormField } from '../../../../shared/ui'
import { CATEGORIES } from '../../constants/feedbackOptions'
import { useReviewForm } from '../../hooks/useReviewForm'
import { useSaveReview } from '../../hooks/useSaveReview'
import { MAX_WORDS, toReviewBody } from '../../utils/reviewRules'
import { CategoryRating } from './CategoryRating'
import { SaveProblem } from './SaveProblem'
import { StarInput } from './StarInput'

// The fields of the review form, Submit and Cancel. Opens only after loading, because useReviewForm takes its first
// values from `review` once. `review` is null for a new review: then `bookingRef` and `providerId` say which stay.
export function ReviewFields({ review, bookingRef, providerId, onReload }) {
  const navigate = useNavigate()
  const { values, errors, wordCount, ...form } = useReviewForm(review)
  const { save, isSaving, problem } = useSaveReview({
    onSaved: () => navigate(ROUTES.reviews, { replace: true }), // Back does not open the finished form again
    onFieldErrors: form.showFieldErrors,
  })

  const handleSubmit = (event) => {
    event.preventDefault()
    if (form.validate()) save({ review, bookingRef, providerId, body: toReviewBody(values) })
  }

  return (
    <form onSubmit={handleSubmit} noValidate>
      {/* While saving, the whole form is locked: no second Submit, no change halfway. */}
      <fieldset disabled={isSaving} className="m-0 flex min-w-0 flex-col gap-5 border-0 p-0">
        <StarInput label="Overall" value={values.overall} onChange={form.setOverall} error={errors.overall} />

        <div className="flex flex-col gap-4 rounded-xl border border-slate-200 bg-gray-50 p-4">
          <p className="m-0 text-sm text-gray-600">Choose 0 to 2 options per group. The options depend on the stars.</p>
          {CATEGORIES.map((category) => (
            <CategoryRating
              key={category.key}
              category={category}
              rating={values[category.key]}
              error={errors[category.key]}
              onStars={(stars) => form.setStars(category.key, stars)}
              onToggleOption={(code) => form.toggleOption(category.key, code)}
            />
          ))}
        </div>

        <div className="flex flex-col gap-1">
          <FormField label="Comments (optional, up to 1,000 words)" error={errors.comment}>
            {(field) => (
              <textarea
                {...field}
                rows={6}
                placeholder="Share details about your stay…"
                value={values.comment}
                onChange={(event) => form.setComment(event.target.value)}
              />
            )}
          </FormField>
          <span className={`text-sm ${wordCount > MAX_WORDS ? 'text-danger' : 'text-gray-600'}`}>
            {`${wordCount.toLocaleString('en-US')} / ${MAX_WORDS.toLocaleString('en-US')} words`}
          </span>
        </div>

        {problem && <SaveProblem problem={problem} onReload={onReload} />}

        <div className="flex flex-wrap items-center gap-3">
          <Button type="submit">{isSaving ? 'Submitting…' : 'Submit review'}</Button>
          <Button variant="secondary" onClick={() => navigate(review ? ROUTES.reviews : ROUTES.myBookings)}>Cancel</Button>
          {Object.keys(errors).length > 0 && (
            <span role="alert" className="text-danger">Please check the fields marked in red.</span>
          )}
        </div>
      </fieldset>
    </form>
  )
}
