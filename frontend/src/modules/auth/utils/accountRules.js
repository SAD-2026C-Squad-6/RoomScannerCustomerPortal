// The rules the forms check before sending (SRS CP-REG-M01 – M04); the backend checks them again.
// Each returns a message for the field, or undefined when it is fine.

// CP-REG-M02: only letters, digits, "-" and "_" before the @, so john.doe@… is refused.
const EMAIL = /^[a-z0-9_-]+@[a-z0-9_-]+(\.[a-z0-9_-]+)+$/i
const PHONE = /^\d{1,12}$/
const PASSWORD = /^(?=.*\d)(?=.*[A-Z])(?=.*[^A-Za-z0-9]).{8,}$/

// The fields that the create-account form and the Google form share (PersonalFields).
export const EMPTY_PERSONAL = { phone: { callingCode: '+61', number: '' }, countryOfResidence: '', birthday: '' }

export const PASSWORD_HINT = 'At least 8 characters, with 1 number, 1 special character and 1 uppercase letter.'

const MESSAGES = {
  email: 'Please enter a valid email address. Before the @, use only letters, digits, - and _.',
  phone: 'Use digits only, up to 12.',
  countryOfResidence: 'Required.',
  birthday: 'Required.',
  passportNumber: 'Please check the passport number.',
  password: PASSWORD_HINT,
  repeatPassword: 'Passwords do not match.',
}
export const PHONE_TAKEN = 'This phone number is already registered.'

const checks = {
  email: ({ email }) => EMAIL.test(email),
  phone: ({ phone }) => PHONE.test(phone.number),
  countryOfResidence: (form) => Boolean(form.countryOfResidence),
  birthday: (form) => Boolean(form.birthday),
  password: ({ password }) => PASSWORD.test(password),
  repeatPassword: (form) => form.password === form.repeatPassword,
}

// { field: message } for the given fields that are not valid.
export function formErrors(form, fields) {
  return Object.fromEntries(fields.filter((field) => !checks[field](form)).map((field) => [field, MESSAGES[field]]))
}

// The same shape from a 400 VALIDATION_FAILED. "phone.number" and "phone.callingCode" both belong to Phone.
export function serverErrors(details) {
  return Object.fromEntries(
    details.map(({ field }) => field.split('.')[0]).map((field) => [field, MESSAGES[field] ?? 'Please check this field.']),
  )
}
