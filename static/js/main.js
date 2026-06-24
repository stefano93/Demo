document.addEventListener('DOMContentLoaded', () => {

  // Navbar scroll effect
  const navbar = document.querySelector('.navbar');
  if (navbar) {
    window.addEventListener('scroll', () => {
      navbar.classList.toggle('scrolled', window.scrollY > 40);
    });
  }

  // Auto-dismiss flash messages
  const flashContainer = document.querySelector('.flash-container');
  if (flashContainer) {
    flashContainer.querySelectorAll('.flash-item').forEach((el, i) => {
      setTimeout(() => el.style.opacity = '0', 4000 + i * 200);
      setTimeout(() => el.remove(), 4400 + i * 200);
      el.addEventListener('click', () => el.remove());
    });
  }

  // Animated stats counter
  const statNumbers = document.querySelectorAll('[data-count]');
  if (statNumbers.length) {
    const observer = new IntersectionObserver((entries) => {
      entries.forEach(entry => {
        if (entry.isIntersecting) {
          animateCounter(entry.target);
          observer.unobserve(entry.target);
        }
      });
    }, { threshold: 0.5 });
    statNumbers.forEach(el => observer.observe(el));
  }

  function animateCounter(el) {
    const target = parseInt(el.dataset.count, 10);
    const duration = 1800;
    const start = performance.now();
    const tick = (now) => {
      const elapsed = now - start;
      const progress = Math.min(elapsed / duration, 1);
      const eased = 1 - Math.pow(1 - progress, 3);
      el.textContent = Math.floor(eased * target) + (el.dataset.suffix || '');
      if (progress < 1) requestAnimationFrame(tick);
      else el.textContent = target + (el.dataset.suffix || '');
    };
    requestAnimationFrame(tick);
  }

  // Gallery tabs
  const galleryTabs = document.querySelectorAll('.gallery-tab');
  const gallerySections = document.querySelectorAll('.gallery-section');
  galleryTabs.forEach(tab => {
    tab.addEventListener('click', () => {
      const target = tab.dataset.tab;
      galleryTabs.forEach(t => t.classList.remove('active'));
      tab.classList.add('active');
      gallerySections.forEach(s => {
        s.style.display = s.dataset.section === target ? 'block' : 'none';
      });
    });
  });

  // Lightbox for gallery images
  const lightbox = document.getElementById('lightbox');
  if (lightbox) {
    const lightboxImg = lightbox.querySelector('img');
    document.querySelectorAll('.gallery-card[data-src]').forEach(card => {
      card.addEventListener('click', () => {
        const src = card.dataset.src;
        if (src) {
          lightboxImg.src = src;
          lightbox.classList.add('active');
          document.body.style.overflow = 'hidden';
        }
      });
    });
    lightbox.querySelector('.lightbox-close').addEventListener('click', closeLightbox);
    lightbox.addEventListener('click', e => { if (e.target === lightbox) closeLightbox(); });
    document.addEventListener('keydown', e => { if (e.key === 'Escape') closeLightbox(); });

    function closeLightbox() {
      lightbox.classList.remove('active');
      document.body.style.overflow = '';
    }
  }

  // Password strength indicator
  const pwdInput = document.getElementById('password');
  const pwdStrength = document.getElementById('pwd-strength');
  if (pwdInput && pwdStrength) {
    pwdInput.addEventListener('input', () => {
      const val = pwdInput.value;
      let strength = 0;
      if (val.length >= 8) strength++;
      if (/[A-Z]/.test(val)) strength++;
      if (/[0-9]/.test(val)) strength++;
      if (/[^A-Za-z0-9]/.test(val)) strength++;
      const labels = ['', 'Debole', 'Discreta', 'Buona', 'Ottima'];
      const colors = ['', '#ef4444', '#f59e0b', '#10b981', '#059669'];
      pwdStrength.textContent = val.length ? `Sicurezza: ${labels[strength]}` : '';
      pwdStrength.style.color = colors[strength];
    });
  }

  // Confirm password match indicator
  const confirmInput = document.getElementById('confirm_password');
  const matchMsg = document.getElementById('pwd-match');
  if (confirmInput && matchMsg && pwdInput) {
    confirmInput.addEventListener('input', () => {
      if (!confirmInput.value) { matchMsg.textContent = ''; return; }
      const match = pwdInput.value === confirmInput.value;
      matchMsg.textContent = match ? '✓ Le password coincidono' : '✗ Le password non coincidono';
      matchMsg.style.color = match ? '#10b981' : '#ef4444';
    });
  }

  // Event category badge coloring
  document.querySelectorAll('.event-badge').forEach(badge => {
    const cat = badge.textContent.trim().toLowerCase();
    const classMap = { gara: 'badge-gara', stage: 'badge-stage', esame: 'badge-esame', evento: 'badge-evento', allenamento: 'badge-allenamento' };
    badge.classList.add(classMap[cat] || 'badge-evento');
  });

  // Category pill coloring in admin table
  document.querySelectorAll('[data-category]').forEach(el => {
    const cat = el.dataset.category.toLowerCase();
    const classMap = { gara: 'badge-gara', stage: 'badge-stage', esame: 'badge-esame', evento: 'badge-evento', allenamento: 'badge-allenamento' };
    el.classList.add('event-badge', classMap[cat] || 'badge-evento');
  });

});
