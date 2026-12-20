import { useState } from 'react'

// The room's photos: one large, and all of them small underneath. Clicking a small one makes it the large one.
// `images` are links, in the Provider Portal's order. With a single photo there is nothing to choose, so no small ones.

export function RoomGallery({ images, roomName }) {
  const [selected, setSelected] = useState(0) // the place of the large photo in the list

  if (images.length === 0) {
    return (
      <div className="flex aspect-video items-center justify-center rounded-md border border-dashed border-slate-300 text-gray-600">
        No photos yet
      </div>
    )
  }

  return (
    <div className="flex flex-col gap-3">
      <img
        src={images[selected]}
        alt={`${roomName}, photo ${selected + 1} of ${images.length}`}
        className="aspect-video w-full rounded-md object-cover"
      />
      {images.length > 1 && (
        <div className="grid grid-cols-3 gap-3">
          {images.map((image, index) => (
            <button
              key={image}
              type="button"
              aria-label={`Show photo ${index + 1}`}
              aria-pressed={index === selected}
              onClick={() => setSelected(index)}
              className={`cursor-pointer overflow-hidden rounded-md border-2 p-0 ${index === selected ? 'border-primary' : 'border-transparent'}`}
            >
              <img src={image} alt="" className="block aspect-video w-full object-cover" />
            </button>
          ))}
        </div>
      )}
    </div>
  )
}
