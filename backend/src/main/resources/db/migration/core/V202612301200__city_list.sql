-- Team 11 owns the city list. On 30 Dec they sent the whole list: 20 cities. We had four of them; these are the other 16.
-- With these the pages have the whole list before the backend asks Team 11 for it at the start (CityListFetch).
-- Queensland (Brisbane, Gold Coast, Cairns) has no summer time, so its zone is not Sydney's. Canberra uses Sydney's.
UPDATE city SET name = 'Viet Tri' WHERE city_id = 'VN-VTR';

INSERT INTO city (city_id, country_code, name, time_zone) VALUES
    ('VN-HAN', 'VN', 'Hanoi', 'Asia/Ho_Chi_Minh'),
    ('VN-DAD', 'VN', 'Da Nang', 'Asia/Ho_Chi_Minh'),
    ('VN-HOI', 'VN', 'Hoi An', 'Asia/Ho_Chi_Minh'),
    ('VN-HUE', 'VN', 'Hue', 'Asia/Ho_Chi_Minh'),
    ('VN-NHA', 'VN', 'Nha Trang', 'Asia/Ho_Chi_Minh'),
    ('VN-HLG', 'VN', 'Ha Long', 'Asia/Ho_Chi_Minh'),
    ('VN-DLI', 'VN', 'Da Lat', 'Asia/Ho_Chi_Minh'),
    ('VN-PQC', 'VN', 'Phu Quoc', 'Asia/Ho_Chi_Minh'),
    ('AU-BNE', 'AU', 'Brisbane', 'Australia/Brisbane'),
    ('AU-OOL', 'AU', 'Gold Coast', 'Australia/Brisbane'),
    ('AU-CNS', 'AU', 'Cairns', 'Australia/Brisbane'),
    ('AU-PER', 'AU', 'Perth', 'Australia/Perth'),
    ('AU-ADL', 'AU', 'Adelaide', 'Australia/Adelaide'),
    ('AU-CBR', 'AU', 'Canberra', 'Australia/Sydney'),
    ('AU-HBA', 'AU', 'Hobart', 'Australia/Hobart'),
    ('AU-DRW', 'AU', 'Darwin', 'Australia/Darwin')
ON CONFLICT DO NOTHING;
