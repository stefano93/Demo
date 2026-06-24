from flask import Flask, render_template, request, redirect, url_for, session, flash, jsonify
import csv
import os
import uuid
from datetime import datetime, date
from functools import wraps
from werkzeug.security import generate_password_hash, check_password_hash

app = Flask(__name__)
app.secret_key = os.environ.get('SECRET_KEY', 'karate-dojo-secure-key-2024-change-in-prod')

BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DATA_DIR = os.path.join(BASE_DIR, 'data')
USERS_CSV = os.path.join(DATA_DIR, 'users.csv')
EVENTS_CSV = os.path.join(DATA_DIR, 'events.csv')
GALLERY_CSV = os.path.join(DATA_DIR, 'gallery.csv')

USERS_FIELDS = ['id', 'username', 'email', 'password_hash', 'role', 'created_at']
EVENTS_FIELDS = ['id', 'title', 'description', 'date', 'time', 'location', 'category']
GALLERY_FIELDS = ['id', 'title', 'type', 'url', 'description', 'created_at']


def read_csv(filepath):
    if not os.path.exists(filepath):
        return []
    with open(filepath, 'r', newline='', encoding='utf-8') as f:
        return list(csv.DictReader(f))


def write_csv(filepath, fieldnames, rows):
    with open(filepath, 'w', newline='', encoding='utf-8') as f:
        writer = csv.DictWriter(f, fieldnames=fieldnames)
        writer.writeheader()
        writer.writerows(rows)


def init_data():
    os.makedirs(DATA_DIR, exist_ok=True)

    if not os.path.exists(USERS_CSV):
        write_csv(USERS_CSV, USERS_FIELDS, [{
            'id': str(uuid.uuid4()),
            'username': 'admin',
            'email': 'admin@karatedojo.it',
            'password_hash': generate_password_hash('Admin2024!'),
            'role': 'admin',
            'created_at': datetime.now().isoformat()
        }])

    if not os.path.exists(EVENTS_CSV):
        sample_events = [
            {'id': str(uuid.uuid4()), 'title': 'Campionato Regionale Karate',
             'description': 'Gara regionale per tutte le categorie di età. Partecipazione aperta a tutti i tesserati FIJLKAM.',
             'date': '2026-07-05', 'time': '09:00', 'location': 'Palasport Roma EUR', 'category': 'Gara'},
            {'id': str(uuid.uuid4()), 'title': 'Stage con Maestro Tanaka',
             'description': 'Stage intensivo di due giorni con il Maestro Kenji Tanaka, 8° Dan. Posti limitati a 40 partecipanti.',
             'date': '2026-07-19', 'time': '10:00', 'location': 'Dojo Principale - Via Roma 45', 'category': 'Stage'},
            {'id': str(uuid.uuid4()), 'title': 'Esami di Passaggio di Grado',
             'description': 'Esami per il passaggio dal livello kyu al dan. Prenotazione obbligatoria entro il 05/08.',
             'date': '2026-08-10', 'time': '14:00', 'location': 'Sede FIJLKAM Regionale', 'category': 'Esame'},
            {'id': str(uuid.uuid4()), 'title': 'Coppa Italia Junior',
             'description': 'Competizione nazionale per le categorie junior. Iscrizioni entro il 01/08/2026.',
             'date': '2026-08-22', 'time': '08:30', 'location': 'PalaKarate Milano', 'category': 'Gara'},
            {'id': str(uuid.uuid4()), 'title': 'Open Day - Prova Gratuita',
             'description': 'Giornata di apertura per nuovi iscritti. Prova gratuita per bambini dai 5 anni e adulti.',
             'date': '2026-09-06', 'time': '10:00', 'location': 'Dojo Principale - Via Roma 45', 'category': 'Evento'},
            {'id': str(uuid.uuid4()), 'title': 'Allenamento Congiunto',
             'description': 'Sessione di allenamento congiunto con le associazioni affiliate della regione.',
             'date': '2026-09-20', 'time': '15:00', 'location': 'Dojo Principale - Via Roma 45', 'category': 'Allenamento'},
        ]
        write_csv(EVENTS_CSV, EVENTS_FIELDS, sample_events)

    if not os.path.exists(GALLERY_CSV):
        sample_gallery = [
            {'id': str(uuid.uuid4()), 'title': 'Campionato Regionale 2025',
             'type': 'image', 'url': '',
             'description': 'I nostri atleti al Campionato Regionale 2025',
             'created_at': datetime.now().isoformat()},
            {'id': str(uuid.uuid4()), 'title': 'Stage Estivo 2025',
             'type': 'image', 'url': '',
             'description': 'Momenti dello stage estivo con i maestri ospiti',
             'created_at': datetime.now().isoformat()},
            {'id': str(uuid.uuid4()), 'title': 'Allenamento Kata',
             'type': 'image', 'url': '',
             'description': 'Sessione di allenamento kata avanzato',
             'created_at': datetime.now().isoformat()},
            {'id': str(uuid.uuid4()), 'title': 'Premiazioni Coppa Italia',
             'type': 'image', 'url': '',
             'description': 'Le premiazioni della Coppa Italia 2025',
             'created_at': datetime.now().isoformat()},
            {'id': str(uuid.uuid4()), 'title': 'Dimostrazione Kata - Video',
             'type': 'video', 'url': 'https://www.youtube.com/embed/dQw4w9WgXcQ',
             'description': 'Dimostrazione di kata avanzato del nostro team agonistico',
             'created_at': datetime.now().isoformat()},
            {'id': str(uuid.uuid4()), 'title': 'Highlights Kumite 2025',
             'type': 'video', 'url': 'https://www.youtube.com/embed/dQw4w9WgXcQ',
             'description': 'I migliori momenti del campionato di kumite 2025',
             'created_at': datetime.now().isoformat()},
        ]
        write_csv(GALLERY_CSV, GALLERY_FIELDS, sample_gallery)


def login_required(f):
    @wraps(f)
    def decorated(*args, **kwargs):
        if 'user_id' not in session:
            flash('Effettua il login per accedere a questa pagina.', 'warning')
            return redirect(url_for('login', next=request.url))
        return f(*args, **kwargs)
    return decorated


def admin_required(f):
    @wraps(f)
    def decorated(*args, **kwargs):
        if 'user_id' not in session:
            flash('Effettua il login per accedere a questa pagina.', 'warning')
            return redirect(url_for('login'))
        if session.get('role') != 'admin':
            flash('Non hai i permessi per accedere a questa sezione.', 'danger')
            return redirect(url_for('index'))
        return f(*args, **kwargs)
    return decorated


@app.route('/')
def index():
    events = read_csv(EVENTS_CSV)
    today_str = date.today().isoformat()
    upcoming = sorted(
        [e for e in events if e['date'] >= today_str],
        key=lambda x: x['date']
    )[:3]
    return render_template('index.html', upcoming_events=upcoming)


@app.route('/calendario')
def calendario():
    events = read_csv(EVENTS_CSV)
    return render_template('calendar.html', events=events)


@app.route('/api/events')
def api_events():
    return jsonify(read_csv(EVENTS_CSV))


@app.route('/galleria')
def galleria():
    items = read_csv(GALLERY_CSV)
    return render_template('gallery.html',
                           images=[i for i in items if i['type'] == 'image'],
                           videos=[i for i in items if i['type'] == 'video'])


@app.route('/login', methods=['GET', 'POST'])
def login():
    if 'user_id' in session:
        return redirect(url_for('dashboard'))

    if request.method == 'POST':
        email = request.form.get('email', '').strip().lower()
        password = request.form.get('password', '')

        if not email or not password:
            flash('Inserisci email e password.', 'danger')
            return render_template('login.html')

        users = read_csv(USERS_CSV)
        user = next((u for u in users if u['email'].lower() == email), None)

        if user and check_password_hash(user['password_hash'], password):
            session.permanent = True
            session['user_id'] = user['id']
            session['username'] = user['username']
            session['email'] = user['email']
            session['role'] = user['role']
            flash(f'Bentornato, {user["username"]}!', 'success')
            next_url = request.args.get('next')
            return redirect(next_url or url_for('dashboard'))
        else:
            flash('Email o password non corretti. Riprova.', 'danger')

    return render_template('login.html')


@app.route('/registrazione', methods=['GET', 'POST'])
def registrazione():
    if 'user_id' in session:
        return redirect(url_for('dashboard'))

    form_data = {}
    if request.method == 'POST':
        username = request.form.get('username', '').strip()
        email = request.form.get('email', '').strip().lower()
        password = request.form.get('password', '')
        confirm = request.form.get('confirm_password', '')
        form_data = {'username': username, 'email': email}

        errors = []
        if not all([username, email, password, confirm]):
            errors.append('Tutti i campi sono obbligatori.')
        elif len(username) < 3:
            errors.append('Lo username deve avere almeno 3 caratteri.')
        elif len(password) < 8:
            errors.append('La password deve avere almeno 8 caratteri.')
        elif password != confirm:
            errors.append('Le password non coincidono.')
        elif '@' not in email or '.' not in email:
            errors.append('Inserisci un indirizzo email valido.')

        if not errors:
            users = read_csv(USERS_CSV)
            if any(u['email'].lower() == email for u in users):
                errors.append('Questa email è già registrata.')
            elif any(u['username'].lower() == username.lower() for u in users):
                errors.append('Questo username è già in uso.')

        if errors:
            for err in errors:
                flash(err, 'danger')
            return render_template('register.html', form_data=form_data)

        users = read_csv(USERS_CSV)
        users.append({
            'id': str(uuid.uuid4()),
            'username': username,
            'email': email,
            'password_hash': generate_password_hash(password),
            'role': 'member',
            'created_at': datetime.now().isoformat()
        })
        write_csv(USERS_CSV, USERS_FIELDS, users)
        flash('Registrazione completata! Effettua il login per continuare.', 'success')
        return redirect(url_for('login'))

    return render_template('register.html', form_data=form_data)


@app.route('/logout')
def logout():
    name = session.get('username', '')
    session.clear()
    flash(f'Arrivederci, {name}! Logout effettuato con successo.', 'info')
    return redirect(url_for('index'))


@app.route('/dashboard')
@login_required
def dashboard():
    users = read_csv(USERS_CSV)
    current_user = next((u for u in users if u['id'] == session['user_id']), None)
    today_str = date.today().isoformat()
    events = sorted(
        [e for e in read_csv(EVENTS_CSV) if e['date'] >= today_str],
        key=lambda x: x['date']
    )[:5]
    total_members = sum(1 for u in users if u['role'] == 'member')
    return render_template('dashboard.html', user=current_user,
                           upcoming_events=events, total_members=total_members)


@app.route('/admin/eventi', methods=['GET', 'POST'])
@admin_required
def admin_eventi():
    if request.method == 'POST':
        action = request.form.get('action')
        events = read_csv(EVENTS_CSV)

        if action == 'add':
            title = request.form.get('title', '').strip()
            event_date = request.form.get('date', '')
            if not title or not event_date:
                flash('Titolo e data sono obbligatori.', 'danger')
            else:
                events.append({
                    'id': str(uuid.uuid4()),
                    'title': title,
                    'description': request.form.get('description', '').strip(),
                    'date': event_date,
                    'time': request.form.get('time', ''),
                    'location': request.form.get('location', '').strip(),
                    'category': request.form.get('category', 'Evento')
                })
                write_csv(EVENTS_CSV, EVENTS_FIELDS, events)
                flash('Evento aggiunto con successo!', 'success')

        elif action == 'delete':
            event_id = request.form.get('event_id')
            events = [e for e in events if e['id'] != event_id]
            write_csv(EVENTS_CSV, EVENTS_FIELDS, events)
            flash('Evento eliminato.', 'info')

        return redirect(url_for('admin_eventi'))

    events = sorted(read_csv(EVENTS_CSV), key=lambda x: x['date'])
    return render_template('admin_events.html', events=events)


@app.route('/admin/galleria', methods=['GET', 'POST'])
@admin_required
def admin_galleria():
    if request.method == 'POST':
        action = request.form.get('action')
        items = read_csv(GALLERY_CSV)

        if action == 'add':
            title = request.form.get('title', '').strip()
            url = request.form.get('url', '').strip()
            if not title:
                flash('Il titolo è obbligatorio.', 'danger')
            else:
                items.append({
                    'id': str(uuid.uuid4()),
                    'title': title,
                    'type': request.form.get('type', 'image'),
                    'url': url,
                    'description': request.form.get('description', '').strip(),
                    'created_at': datetime.now().isoformat()
                })
                write_csv(GALLERY_CSV, GALLERY_FIELDS, items)
                flash('Elemento aggiunto alla galleria!', 'success')

        elif action == 'delete':
            item_id = request.form.get('item_id')
            items = [i for i in items if i['id'] != item_id]
            write_csv(GALLERY_CSV, GALLERY_FIELDS, items)
            flash('Elemento rimosso dalla galleria.', 'info')

        return redirect(url_for('admin_galleria'))

    items = read_csv(GALLERY_CSV)
    return render_template('admin_gallery.html',
                           images=[i for i in items if i['type'] == 'image'],
                           videos=[i for i in items if i['type'] == 'video'])


if __name__ == '__main__':
    init_data()
    app.run(debug=True, host='0.0.0.0', port=5000)
